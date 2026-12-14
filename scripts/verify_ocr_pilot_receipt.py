"""Check a paired OCR evidence bundle against its receipt, without running OCR."""

import argparse
import hashlib
import json
import math
import statistics
from pathlib import Path

from docintel.config import ROOT
from docintel.evaluation.product import evaluate
from document_pipeline.config import PipelineConfig

COUNT_KEYS = (
    "present",
    "correct",
    "fp",
    "fn",
    "absent",
    "extra_fill",
    "unreadable",
    "unreadable_abstained",
)


def expect(actual, expected, label: str) -> None:
    if actual != expected:
        raise ValueError(f"Mismatch: {label}")


def read_checked(path: Path, sha256: str):
    content = path.read_bytes()
    expect(
        hashlib.sha256(content).hexdigest(),
        sha256,
        f"{path.parent.name}/{path.name} SHA-256",
    )
    return json.loads(content)


def counts(metrics: dict) -> dict:
    return {key: metrics[key] for key in COUNT_KEYS}


def verify_metrics(report: dict, records: list[dict], arm: dict, name: str) -> None:
    recomputed = evaluate(records)
    groups: dict[str, list[dict]] = {}
    for record in records:
        groups.setdefault(record["document_type"], []).append(record)
    by_type = {kind: evaluate(group) for kind, group in groups.items()}
    for key, value in recomputed.items():
        expect(report[key], value, f"{name} recomputed {key}")
    expect(report["by_document_type"], by_type, f"{name} raw by_document_type")
    expect(arm["metrics"], counts(recomputed["micro"]), f"{name} receipt metrics")
    expect(
        arm["fields"],
        {field: counts(metrics) for field, metrics in recomputed["fields"].items()},
        f"{name} receipt fields",
    )
    expect(
        arm["by_document_type"],
        {kind: counts(metrics["micro"]) for kind, metrics in by_type.items()},
        f"{name} receipt by_document_type",
    )
    expect(
        arm["document_exact_match"],
        recomputed["document_exact_match"],
        f"{name} document match",
    )


def verify_arm(root: Path, receipt: dict, name: str, psm: int) -> list[dict]:
    arm = receipt[name]
    directory = root / f"psm{psm}"
    report = read_checked(directory / "report.json", arm["report_sha256"])
    records = read_checked(directory / "predictions.json", arm["predictions_sha256"])
    config = PipelineConfig.model_validate(arm["config"])
    expect(config.psm, psm, f"{name} PSM")
    expect(config.sha256, arm["config_sha256"], f"{name} resolved config")

    for key, expected in (
        ("run_id", arm["run_id"]),
        ("split", receipt["split"]),
        ("dataset_version", receipt["dataset"]),
        ("manifest_sha256", receipt["manifest_sha256"]),
        ("documents", receipt["unique_documents"]),
    ):
        expect(report[key], expected, f"{name} report {key}")
    verify_metrics(report, records, arm, name)

    timings = []
    for record in records:
        sample = record["sample_id"]
        meta = record["prediction"]["metadata"]
        expect(meta["prediction_source"], "model", f"{name} {sample} prediction source")
        for key in (
            "config_sha256",
            "engine_version",
            "model_revision",
            "model_sha256",
            "pipeline_source_sha256",
            "rules_sha256",
        ):
            expect(meta[key], arm[key], f"{name} {sample} {key}")
        expect(meta["config"], arm["config"], f"{name} {sample} config")
        expect(
            meta["git_commit"], arm["source_commit"], f"{name} {sample} source commit"
        )
        expect(meta["git_dirty"], False, f"{name} {sample} dirty source")
        elapsed = meta["elapsed_seconds"]
        if not math.isfinite(elapsed) or not 0 <= elapsed <= config.timeout_seconds:
            raise ValueError(f"Invalid elapsed_seconds: {name} {sample}")
        timings.append(elapsed)

    if not timings:
        raise ValueError(f"No timed documents: {name}")
    p95 = sorted(timings)[math.ceil(0.95 * len(timings)) - 1]
    for key, value in (
        ("median_seconds", statistics.median(timings)),
        ("p95_nearest_rank_seconds", p95),
        ("max_seconds", max(timings)),
    ):
        expect(arm["performance"][key], value, f"{name} receipt {key}")
    return records


def verify(receipt: dict, root: Path) -> None:
    control = verify_arm(root, receipt, "control", 6)
    pilot = verify_arm(root, receipt, "pilot", 4)
    before, after = receipt["control"], receipt["pilot"]
    differences = {
        key for key, value in before["config"].items() if value != after["config"][key]
    }
    expect(differences, {"psm", "version"}, "paired config differences")
    for key in (
        "source_commit",
        "engine_version",
        "model_revision",
        "model_sha256",
        "pipeline_source_sha256",
        "rules_sha256",
    ):
        expect(before[key], after[key], f"paired {key}")
    sample_ids = {row["sample_id"] for row in control}
    expect(len(sample_ids), receipt["unique_documents"], "unique paired documents")
    targets = {
        (case["sample_id"], case["field"])
        for case in receipt["changes_and_targets"]
        if case["target"]
    }
    seen = set()
    target_fixes = regressions = new_unreadable_values = 0
    for left, right in zip(control, pilot, strict=True):
        sample = left["sample_id"]
        for key in ("sample_id", "document_type", "gold"):
            expect(left[key], right[key], f"paired {sample} {key}")
        expect(
            left["prediction"]["metadata"]["input_sha256"],
            right["prediction"]["metadata"]["input_sha256"],
            f"paired {sample} input SHA-256",
        )
        left_fields, right_fields = (
            {
                field["field_id"]: field["normalized_value"]
                for field in row["prediction"]["fields"]
            }
            for row in (left, right)
        )
        for field, gold in left["gold"]["fields"].items():
            value, old, new = gold["value"], left_fields[field], right_fields[field]
            key = (sample, field)
            seen.add(key)
            if gold["status"] == "present":
                was_correct = type(value) is type(old) and value == old
                is_correct = type(value) is type(new) and value == new
                target_fixes += key in targets and not was_correct and is_correct
                regressions += was_correct and not is_correct
            else:
                new_unreadable_values += old is None and new is not None
    expect(targets - seen, set(), "target coverage")
    expect(target_fixes, receipt["target_fix_count"], "paired target fixes")
    expect(
        regressions, receipt["present_regression_count"], "paired present regressions"
    )
    expect(
        new_unreadable_values,
        receipt["new_non_readable_count"],
        "new absent/unreadable values",
    )


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("receipt", type=Path)
    parser.add_argument(
        "output_root", type=Path, help="Directory containing psm6/ and psm4/"
    )
    args = parser.parse_args()
    try:
        receipt = json.loads(args.receipt.read_bytes())
        manifest = ROOT / "data/manifests/product.json"
        read_checked(manifest, receipt["manifest_sha256"])
        verify(receipt, args.output_root)
    except (KeyError, OSError, TypeError, ValueError) as error:
        parser.exit(1, f"OCR receipt verification failed: {error}\n")
    print(
        f"OCR receipt verification PASS: {receipt['unique_documents']} paired documents"
    )


if __name__ == "__main__":
    main()
