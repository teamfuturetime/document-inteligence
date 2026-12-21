"""Measure native OCR subprocess trees with the pinned Paddle environment's psutil."""

import argparse
import hashlib
import json
import math
import os
import platform
import statistics
import subprocess
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SAMPLE_IDS = tuple(f"HD{i:02d}" for i in range(1, 11))


def size_bytes(path):
    if not path.is_dir():
        return None
    return sum(file.stat().st_size for file in path.rglob("*") if file.is_file())


def inspect_receipt(path, engine):
    if not path.is_file():
        return {"receipt_status": "missing"}
    try:
        content = path.read_bytes()
        receipt = json.loads(content)
        rows = receipt["results"]
        if receipt.get("engine") != engine:
            raise ValueError("Engine mismatch")
        if sorted(row["sample"] for row in rows) != list(SAMPLE_IDS):
            raise ValueError("Incomplete sample inventory")
        inferred = {
            row["sample"]: row["input_sha256"]
            for row in rows
            if row["status"] == "inferred"
        }
        statuses = {row["sample"]: row["status"] for row in rows}
        provenance = {
            row["sample"]: {
                key: row.get("prediction", {}).get("metadata", {}).get(key)
                for key in (
                    "engine_version",
                    "model_sha256",
                    "config_sha256",
                    "rules_sha256",
                )
            }
            for row in rows
            if row["status"] == "inferred"
        }
        return {
            "receipt_status": "complete"
            if len(inferred) == len(SAMPLE_IDS)
            else "partial",
            "receipt_sha256": hashlib.sha256(content).hexdigest(),
            "inferred_inputs": inferred,
            "sample_statuses": statuses,
            "native_provenance": provenance,
        }
    except (OSError, ValueError, KeyError, TypeError):
        return {"receipt_status": "invalid"}


def terminate_tree(parent, psutil):
    try:
        children = parent.children(recursive=True)
    except psutil.NoSuchProcess:
        return
    processes = [*children, parent]
    for process in processes:
        try:
            process.terminate()
        except psutil.NoSuchProcess:
            pass
    _, alive = psutil.wait_procs(processes, timeout=3)
    for process in alive:
        try:
            process.kill()
        except psutil.NoSuchProcess:
            pass


def measure(engine, backend_python, output, timeout_seconds=600):
    import psutil

    command = [
        str(backend_python),
        str(ROOT / "scripts/run_paddle_samples.py"),
        "--engine",
        engine,
        "--output",
        str(output),
    ]
    started = time.monotonic()
    process = subprocess.Popen(command, cwd=ROOT)
    parent = psutil.Process(process.pid)
    peak_rss = 0
    cpu_by_pid = {}
    timed_out = False
    while process.poll() is None:
        if time.monotonic() - started > timeout_seconds:
            timed_out = True
            terminate_tree(parent, psutil)
            process.wait(timeout=5)
            break
        rss = 0
        try:
            children = [parent, *parent.children(recursive=True)]
        except psutil.NoSuchProcess:
            children = []
        for child in children:
            try:
                rss += child.memory_info().rss
                times = child.cpu_times()
                cpu_by_pid[(child.pid, child.create_time())] = times.user + times.system
            except (psutil.NoSuchProcess, psutil.AccessDenied):
                continue
        peak_rss = max(peak_rss, rss)
        time.sleep(0.05)
    return {
        "engine": engine,
        "exit_code": process.returncode,
        "timed_out": timed_out,
        "wall_seconds": time.monotonic() - started,
        "sampled_cpu_seconds": sum(cpu_by_pid.values()),
        "sampled_peak_tree_rss_bytes": peak_rss,
        "receipt": output.name,
        **inspect_receipt(output, engine),
    }


def valid_resource_observation(row):
    for key in ("wall_seconds", "sampled_cpu_seconds", "sampled_peak_tree_rss_bytes"):
        value = row.get(key)
        if type(value) not in (int, float) or not math.isfinite(value) or value <= 0:
            return False
    return True


def summarize_pairs(rows):
    by_round = {}
    for row in rows:
        pair = by_round.setdefault(row["round"], {})
        if row["engine"] in pair:
            raise ValueError("Duplicate engine observation in resource round")
        pair[row["engine"]] = row
    valid = []
    rejected = []
    baseline = None
    provenance_baseline = None
    for index, pair in sorted(by_round.items()):
        if set(pair) != {"tesseract", "paddleocr"}:
            rejected.append({"round": index, "reason": "missing_engine"})
            continue
        tesseract, paddle = pair["tesseract"], pair["paddleocr"]
        inputs = tesseract.get("inferred_inputs", {})
        if (
            any(
                row["exit_code"] != 0 or row.get("timed_out", False)
                for row in pair.values()
            )
            or not inputs
        ):
            rejected.append({"round": index, "reason": "failed_or_empty"})
            continue
        if not all(valid_resource_observation(row) for row in pair.values()):
            rejected.append({"round": index, "reason": "invalid_resource_observation"})
            continue
        if inputs != paddle.get("inferred_inputs") or tesseract.get(
            "sample_statuses"
        ) != paddle.get("sample_statuses"):
            rejected.append({"round": index, "reason": "unpaired_inputs"})
            continue
        if baseline is not None and inputs != baseline:
            rejected.append({"round": index, "reason": "changed_input_set"})
            continue
        provenance = {
            engine: row.get("native_provenance") for engine, row in pair.items()
        }
        if provenance_baseline is not None and provenance != provenance_baseline:
            rejected.append({"round": index, "reason": "changed_native_provenance"})
            continue
        provenance_baseline = provenance
        baseline = inputs
        valid.append(index)
    result = {
        "valid_rounds": valid,
        "rejected_rounds": rejected,
        "sample_count": len(baseline or {}),
    }
    for engine in ("tesseract", "paddleocr"):
        repeat = [
            row
            for row in rows
            if row["engine"] == engine
            and row["round"] in valid
            and row["phase"] == "repeat"
        ]
        first = next(
            (
                row
                for row in rows
                if row["engine"] == engine
                and row["round"] in valid
                and row["phase"] == "first"
            ),
            None,
        )
        result[engine] = {
            "first_wall_seconds": first["wall_seconds"] if first else None,
            "repeat_rounds": len(repeat),
            "wall_seconds_mean": statistics.mean(row["wall_seconds"] for row in repeat)
            if repeat
            else None,
            "sampled_cpu_seconds_mean": statistics.mean(
                row["sampled_cpu_seconds"] for row in repeat
            )
            if repeat
            else None,
            "peak_sampled_rss_bytes": max(
                (row["sampled_peak_tree_rss_bytes"] for row in repeat), default=None
            ),
        }
    result["complete"] = (
        result["sample_count"] == len(SAMPLE_IDS)
        and not rejected
        and all(
            result[engine]["repeat_rounds"] >= 3
            for engine in ("tesseract", "paddleocr")
        )
        and all(
            result[engine]["first_wall_seconds"] is not None
            for engine in ("tesseract", "paddleocr")
        )
    )
    return result


def main():
    import psutil

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--rounds", type=int, default=3)
    parser.add_argument("--round-timeout", type=float, default=600)
    args = parser.parse_args()
    if (
        args.rounds < 3
        or args.output.exists()
        or not math.isfinite(args.round_timeout)
        or args.round_timeout <= 0
    ):
        parser.error("Require three repeated rounds and new output")
    args.output.mkdir(parents=True)
    backend_python = (
        ROOT
        / "backend/.venv"
        / ("Scripts/python.exe" if os.name == "nt" else "bin/python")
    )
    rows = []
    for index in range(args.rounds + 1):
        for engine in ("tesseract", "paddleocr"):
            row = measure(
                engine,
                backend_python,
                args.output / f"{engine}-{index}.json",
                args.round_timeout,
            )
            rows.append(
                {**row, "round": index, "phase": "first" if index == 0 else "repeat"}
            )
    report = {
        "platform": platform.platform(),
        "cpu": platform.processor(),
        "logical_cpus": psutil.cpu_count(),
        "ram_bytes": psutil.virtual_memory().total,
        "sampling_interval_seconds": 0.05,
        "runtime_bytes": {
            "paddle_models": size_bytes(ROOT / "runtime/paddle-cpu/models"),
            "paddle_environment": size_bytes(ROOT / "runtime/paddle-cpu/.venv"),
            "tesseract_models": size_bytes(ROOT / "runtime/models/tessdata_fast"),
        },
        "rows": rows,
        "paired_summary": summarize_pairs(rows),
        "limitations": [
            "Each OCR subprocess initializes anew; repeat rounds observe warm OS caches, not persistent model inference.",
            "Sampled peak RSS and CPU are lower-bound observations; short-lived exiting descendants may be missed.",
        ],
    }
    (args.output / "performance.json").write_text(
        json.dumps(report, indent=2) + "\n", encoding="utf-8"
    )
    print(json.dumps(report))


if __name__ == "__main__":
    main()
