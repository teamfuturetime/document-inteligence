"""Check a paired OCR evidence bundle against its receipt, without running OCR."""

import argparse
import hashlib
import json
import math
import statistics
from pathlib import Path

from docintel.config import ROOT
from docintel.evaluation.product import evaluate, safe_file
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


def checked_bytes(path: Path, sha256: str) -> bytes:
    content = path.read_bytes()
    expect(
        hashlib.sha256(content).hexdigest(),
        sha256,
        f"{path.parent.name}/{path.name} SHA-256",
    )
    return content


def read_checked(path: Path, sha256: str):
    return json.loads(checked_bytes(path, sha256))


def load_split(root: Path, manifest: dict, receipt: dict) -> dict:
    expect(manifest["purpose"], "model_benchmark", "manifest purpose")
    expect(manifest["dataset_version"], receipt["dataset"], "manifest dataset version")
    expected = {}
    for sample in manifest["samples"]:
        if sample["split"] != receipt["split"]:
            continue
        sample_id = sample["sample_id"]
        if sample_id in expected:
            raise ValueError(f"Duplicate manifest sample: {sample_id}")
        expect(sample["data_origin"], "synthetic", f"{sample_id} data origin")
        checked_bytes(safe_file(root, sample["input_path"]), sample["input_sha256"])
        gold = read_checked(
            safe_file(root, sample["annotation_path"]), sample["annotation_sha256"]
        )
        expect(gold["sample_id"], sample_id, f"{sample_id} annotation sample ID")
        expected[sample_id] = (sample["document_type"], sample["input_sha256"], gold)
    expect(len(expected), receipt["unique_documents"], "manifest split count")
    return expected


def verify_split(records: list[dict], expected: dict, name: str) -> None:
    ids = [record["sample_id"] for record in records]
    expect(set(ids), expected.keys(), f"{name} split membership")
    expect(len(ids), len(expected), f"{name} split count")
    for record in records:
        sample = record["sample_id"]
        kind, image_digest, gold = expected[sample]
        expect(record["document_type"], kind, f"{name} {sample} manifest document type")
        expect(
            record["prediction"]["metadata"]["input_sha256"],
            image_digest,
            f"{name} {sample} manifest input SHA-256",
        )
        expect(
            json.dumps(record["gold"], sort_keys=True),
            json.dumps(gold, sort_keys=True),
            f"{name} {sample} canonical gold",
        )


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


def verify_arm(
    root: Path, receipt: dict, name: str, psm: int, expected_samples: dict
) -> tuple[list[dict], PipelineConfig]:
    arm = receipt[name]
    directory = root / f"psm{psm}"
    report = read_checked(directory / "report.json", arm["report_sha256"])
    records = read_checked(directory / "predictions.json", arm["predictions_sha256"])
    verify_split(records, expected_samples, name)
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
    return records, config


def verify(receipt: dict, root: Path, expected: dict) -> None:
    control, control_config = verify_arm(root, receipt, "control", 6, expected)
    pilot, pilot_config = verify_arm(root, receipt, "pilot", 4, expected)
    before, after = receipt["control"], receipt["pilot"]
    control_values = control_config.model_dump()
    pilot_values = pilot_config.model_dump()
    differences = {
        key for key, value in control_values.items() if value != pilot_values[key]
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
    cases = {
        (case["sample_id"], case["field"]): case
        for case in receipt["changes_and_targets"]
    }
    expect(len(cases), len(receipt["changes_and_targets"]), "unique receipt cases")
    targets = {key for key, case in cases.items() if case["target"]}
    seen = set()
    target_fixes = regressions = new_unreadable_values = 0
    for left, right in zip(control, pilot, strict=True):
        sample = left["sample_id"]
        expect(right["sample_id"], sample, f"paired {sample} sample order")
        left_fields, right_fields = (
            {field["field_id"]: field for field in row["prediction"]["fields"]}
            for row in (left, right)
        )
        for field, gold in left["gold"]["fields"].items():
            value = gold["value"]
            old_field, new_field = left_fields[field], right_fields[field]
            old, new = old_field["normalized_value"], new_field["normalized_value"]
            key = (sample, field)
            was_correct = type(value) is type(old) and value == old
            is_correct = type(value) is type(new) and value == new
            changed = type(old) is not type(new) or old != new
            if changed or key in targets:
                if key not in cases:
                    raise ValueError(f"Missing receipt case: {sample} {field}")
                seen.add(key)
                case = cases[key]
                observed = {
                    "doc_type": left["document_type"],
                    "gold_status": gold["status"],
                    "expected": value,
                    "control": old,
                    "pilot": new,
                    "control_matches": was_correct,
                    "pilot_matches": is_correct,
                    "control_evidence_ids": old_field["evidence_token_ids"],
                    "pilot_evidence_ids": new_field["evidence_token_ids"],
                }
                for label, actual in observed.items():
                    expect(
                        json.dumps(case[label], sort_keys=True),
                        json.dumps(actual, sort_keys=True),
                        f"receipt case {sample} {field} {label}",
                    )
            if gold["status"] == "present":
                target_fixes += key in targets and not was_correct and is_correct
                regressions += was_correct and not is_correct
            else:
                new_unreadable_values += old is None and new is not None
    expect(seen, set(cases), "receipt case coverage")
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
        manifest = read_checked(
            ROOT / "data/manifests/product.json", receipt["manifest_sha256"]
        )
        verify(receipt, args.output_root, load_split(ROOT, manifest, receipt))
    except (KeyError, OSError, TypeError, ValueError) as error:
        parser.exit(1, f"OCR receipt verification failed: {error}\n")
    print(
        f"OCR receipt verification PASS: {receipt['unique_documents']} paired documents"
    )


if __name__ == "__main__":
    main()
