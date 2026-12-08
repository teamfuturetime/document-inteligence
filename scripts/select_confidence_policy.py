"""Profile heuristic abstention on cached validation predictions, never test labels."""

import argparse
import copy
import hashlib
import json
from pathlib import Path

from docintel.config import ROOT
from docintel.evaluation.product import evaluate, read_manifest, safe_file
from document_pipeline.config import PipelineConfig

SELECTION_VERSION = "validation-policy-selection-1.1.0"
IDENTITY_KEYS = (
    "prediction_source",
    "git_commit",
    "git_dirty",
    "pipeline_source_sha256",
    "rules_sha256",
    "model_revision",
    "model_sha256",
    "engine_version",
    "confidence_version",
    "config",
    "config_sha256",
)


def validate_run(report, records, manifest, manifest_hash):
    """Bind profiling to one complete validation split and one candidate."""
    if (
        report.get("split") != "validation"
        or report.get("report_type") != "model_benchmark"
    ):
        raise ValueError("Policy selection only accepts a validation model benchmark")
    if (
        report.get("manifest_sha256") != manifest_hash
        or report.get("dataset_version") != manifest["dataset_version"]
    ):
        raise ValueError("Report does not match the verified manifest")
    expected = {
        sample["sample_id"]: sample
        for sample in manifest["samples"]
        if sample["split"] == "validation"
    }
    if (
        not isinstance(records, list)
        or not records
        or report.get("documents") != len(records)
    ):
        raise ValueError("Report/document support does not match predictions")
    ids = [record["sample_id"] for record in records]
    if len(set(ids)) != len(ids) or set(ids) != set(expected):
        raise ValueError("Predictions must contain each validation sample exactly once")
    reference = report["run_metadata"]
    if (
        report.get("prediction_source") != "model"
        or reference.get("prediction_source") != "model"
    ):
        raise ValueError(
            "Policy selection requires model predictions, not fixture outputs"
        )
    if reference.get("git_dirty") is not False or not reference.get("git_commit"):
        raise ValueError("Policy selection requires a clean candidate source")
    config = PipelineConfig.model_validate(reference["config"])
    if (
        config.minimum_field_ocr_score != 0
        or config.sha256 != reference["config_sha256"]
    ):
        raise ValueError("Use verified baseline predictions without score abstention")
    for record in records:
        sample = expected[record["sample_id"]]
        metadata = record["prediction"]["metadata"]
        if any(
            key not in reference or metadata.get(key) != reference[key]
            for key in IDENTITY_KEYS
        ):
            raise ValueError("Predictions mix candidate/config/model/rules identities")
        if (
            record["document_type"] != sample["document_type"]
            or metadata.get("input_sha256") != sample["input_sha256"]
        ):
            raise ValueError("Prediction identity/input does not match the manifest")
        gold = json.loads(
            safe_file(ROOT, sample["annotation_path"]).read_text(encoding="utf-8")
        )
        if record["gold"] != gold:
            raise ValueError(
                "Cached validation gold does not match the verified annotation"
            )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--run-dir", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument(
        "--manifest", type=Path, default=ROOT / "data/manifests/product.json"
    )
    args = parser.parse_args()
    report_source = (args.run_dir / "report.json").read_bytes()
    report = json.loads(report_source)
    source = (args.run_dir / "predictions.json").read_bytes()
    records = json.loads(source)
    try:
        manifest = read_manifest(ROOT, args.manifest)
        validate_run(
            report,
            records,
            manifest,
            hashlib.sha256(args.manifest.read_bytes()).hexdigest(),
        )
    except (ValueError, KeyError, TypeError) as exc:
        parser.error(f"Invalid validation run: {exc}")
    profiles = []
    for threshold in (0.0, 0.25, 0.5, 0.75):
        candidate = copy.deepcopy(records)
        for record in candidate:
            for field in record["prediction"]["fields"]:
                if field["ocr_score"] is not None and field["ocr_score"] < threshold:
                    field["raw_value"] = field["normalized_value"] = None
                    field["observation"] = "unknown"
        evaluation = evaluate(candidate)
        counts = evaluation["micro"]
        profiles.append(
            {
                "threshold": threshold,
                "correct_present": counts["correct"],
                "present": counts["present"],
                "predicted_non_null": counts["predicted_non_null"],
                "incorrect_non_null": counts["fp"],
                "unreadable": counts["unreadable"],
                "unreadable_abstained": counts["unreadable_abstained"],
                "absent": counts["absent"],
                "extra_fill": counts["extra_fill"],
                "fields": evaluation["fields"],
                "confidence_buckets": evaluation["confidence_buckets"],
            }
        )
    eligible = [
        profile
        for profile in profiles
        if profile["unreadable"] > 0
        and profile["unreadable_abstained"] == profile["unreadable"]
        and profile["correct_present"] >= profiles[0]["correct_present"]
    ]
    result = {
        "selection_version": SELECTION_VERSION,
        "report_type": "validation_policy_selection",
        "source_run_id": report["run_id"],
        "source_manifest_sha256": report["manifest_sha256"],
        "source_predictions_sha256": hashlib.sha256(source).hexdigest(),
        "source_report_sha256": hashlib.sha256(report_source).hexdigest(),
        "profiles": profiles,
        "selected_threshold": eligible[0]["threshold"] if eligible else None,
        "selection_rule": "Smallest grid threshold rejecting unreadable without losing correct present",
        "limitations": "Tiny unreadable support; not calibration or general accuracy",
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8", newline="\n") as stream:
        stream.write(json.dumps(result, ensure_ascii=False, indent=2) + "\n")
    print(
        json.dumps(
            {
                "selected_threshold": result["selected_threshold"],
                "profiles": len(profiles),
            }
        )
    )


if __name__ == "__main__":
    main()
