"""Measure native OCR subprocess trees with the pinned Paddle environment's psutil."""

import argparse
import json
import os
import platform
import subprocess
import time
from pathlib import Path

import psutil

ROOT = Path(__file__).resolve().parents[1]


def size_bytes(path):
    return sum(file.stat().st_size for file in path.rglob("*") if file.is_file())


def measure(engine, backend_python, output):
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
    while process.poll() is None:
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
        "wall_seconds": time.monotonic() - started,
        "sampled_cpu_seconds": sum(cpu_by_pid.values()),
        "sampled_peak_tree_rss_bytes": peak_rss,
        "receipt": output.name,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--rounds", type=int, default=3)
    args = parser.parse_args()
    if args.rounds < 3 or args.output.exists():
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
                engine, backend_python, args.output / f"{engine}-{index}.json"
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
