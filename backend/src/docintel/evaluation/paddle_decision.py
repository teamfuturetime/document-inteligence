"""Audit decision evidence from immutable post-inference receipts."""

import hashlib
import json
from pathlib import Path

MAX_RECEIPT_BYTES = 8 * 1024 * 1024


def unique_keys(pairs):
    value = {}
    for key, item in pairs:
        if key in value:
            raise ValueError(f"Duplicate receipt key: {key}")
        value[key] = item
    return value


def invalid_constant(value):
    raise ValueError(f"Non-finite receipt constant: {value}")


def read_receipt(path: Path):
    with path.open("rb") as stream:
        content = stream.read(MAX_RECEIPT_BYTES + 1)
    if len(content) > MAX_RECEIPT_BYTES:
        raise ValueError("Receipt exceeds byte budget")
    receipt = json.loads(content, object_pairs_hook=unique_keys, parse_constant=invalid_constant)
    if not isinstance(receipt, dict):
        raise ValueError("Receipt root must be an object")
    return receipt, hashlib.sha256(content).hexdigest()


def native_inputs(receipt, engine, manifest):
    from document_pipeline.paddle_sample_inventory import SAMPLE_IDS

    if receipt.get("dataset") != manifest["version"] or receipt.get("engine") != engine:
        raise ValueError("Native receipt identity mismatch")
    rows = receipt["results"]
    if sorted(row["sample"] for row in rows) != list(SAMPLE_IDS):
        raise ValueError("Native receipt sample coverage mismatch")
    inputs = {}
    for row in rows:
        if row["status"] != "inferred":
            continue
        sample = row["sample"]
        digest = row["input_sha256"]
        prediction = row["prediction"]
        metadata = prediction["metadata"]
        if (
            digest != manifest["sha256"].get(f"images/{sample}.png")
            or metadata["input_sha256"] != digest
        ):
            raise ValueError("Native receipt input hash mismatch")
        if metadata.get("prediction_source") != "model":
            raise ValueError("Native prediction source mismatch")
        valid_engine = (
            metadata.get("engine") == "paddleocr"
            if engine == "paddleocr"
            else metadata.get("engine") in (None, "tesseract")
            and str(metadata.get("engine_version", "")).startswith("5.")
        )
        if not valid_engine or prediction.get("document_type") != "hoa_don":
            raise ValueError("Native engine or document provenance mismatch")
        inputs[sample] = digest
    return inputs


FIELDS = ("invoice_number", "invoice_date", "seller_name", "total_amount", "currency")
OUTCOMES = {"correct", "wrong", "missing", "absent_agreement", "false_positive"}


def audit_comparison(report, hashes, paired_inputs):
    from collections import Counter

    from document_pipeline.paddle_sample_inventory import SAMPLE_IDS

    if report["receipt_sha256"] != {
        "paddle": hashes["paddleocr"],
        "tesseract": hashes["tesseract"],
    }:
        raise ValueError("Comparison native receipt hash mismatch")
    rows = report["results"]
    if sorted(row["sample"] for row in rows) != list(SAMPLE_IDS):
        raise ValueError("Comparison coverage mismatch")
    paired = [row for row in rows if "fields" in row]
    if {row["sample"] for row in paired} != set(paired_inputs):
        raise ValueError("Comparison paired sample mismatch")
    if report["paired_count"] != len(paired) or report["coverage"]["paired_field_count"] != len(
        paired
    ) * len(FIELDS):
        raise ValueError("Comparison denominator mismatch")
    for row in paired:
        if set(row["fields"]) != set(FIELDS):
            raise ValueError("Unexpected comparison fields")
        for outcomes in row["fields"].values():
            if set(outcomes) != {"paddle", "tesseract"} or not set(outcomes.values()) <= OUTCOMES:
                raise ValueError("Invalid comparison outcome")
    calculated = {}
    for engine in ("paddle", "tesseract"):
        by_field = {
            field: dict(Counter(row["fields"][field][engine] for row in paired)) for field in FIELDS
        }
        overall = Counter()
        for counts in by_field.values():
            overall.update(counts)
        calculated[engine] = {"overall": dict(overall), "by_field": by_field}
    if report["metrics"] != calculated:
        raise ValueError("Comparison metrics mismatch")
    return {
        "paired_images": len(paired),
        "field_instances": len(paired) * len(FIELDS),
        "metrics": calculated,
    }


def audit_resource(report, hashes, paired_inputs, summarize):
    rows = report["rows"]
    first = {row["engine"]: row["receipt_sha256"] for row in rows if row["round"] == 0}
    if first != hashes:
        raise ValueError("Resource initial pair hash mismatch")
    calculated = summarize(rows)
    if calculated != report["paired_summary"]:
        raise ValueError("Resource summary mismatch")
    valid = calculated["valid_rounds"]
    if len(valid) < 4 or 0 not in valid:
        raise ValueError("Insufficient resource repetitions")
    for row in rows:
        if row["round"] in valid and row.get("inferred_inputs") != paired_inputs:
            raise ValueError("Resource cohort mismatch")
    if calculated["sample_count"] != len(paired_inputs):
        raise ValueError("Resource sample denominator mismatch")
    return calculated


def audit_regions(report, hashes, transcript_hash, paired_inputs, annotations):
    if (
        report["receipt_sha256"] != hashes
        or report["transcript_manifest_sha256"] != transcript_hash
    ):
        raise ValueError("Region evidence hash mismatch")
    if not set(report["annotated_samples"]) <= set(paired_inputs):
        raise ValueError("Region cohort mismatch")
    rows = report["regions"]
    keys = [(row["sample"], row["region_id"]) for row in rows]
    if len(set(keys)) != len(keys):
        raise ValueError("Duplicate source region")
    expected = {
        (record["sample_id"], region["region_id"]): region
        for record in annotations
        for region in record["regions"]
    }
    if set(keys) != set(expected) or any(
        sample not in paired_inputs or sample not in report["annotated_samples"]
        for sample, _ in keys
    ):
        raise ValueError("Region annotation cohort mismatch")
    for row, key in zip(rows, keys, strict=True):
        if (
            row.get("reference") != expected[key]["text"]
            or row.get("source_box") != expected[key]["box"]
        ):
            raise ValueError("Region annotation reference or frame mismatch")
    paired = [row for row in rows if row["paired_scorable"]]
    counts = (
        "reference_characters",
        "substitutions",
        "deletions",
        "insertions",
        "edit_distance",
        "accent_only_substitutions",
    )
    summary = {
        "annotated_regions": len(rows),
        "paired_regions": len(paired),
        "ambiguous_regions": len(rows) - len(paired),
    }
    for engine in ("paddleocr", "tesseract"):
        totals = dict.fromkeys(counts, 0)
        missing = 0
        for row in paired:
            item = row["engines"][engine]
            edits = item["edits"]
            if any(type(edits[key]) is not int or edits[key] < 0 for key in counts):
                raise ValueError("Invalid character edit count")
            if (
                edits["edit_distance"]
                != sum(edits[key] for key in ("substitutions", "deletions", "insertions"))
                or edits["accent_only_substitutions"] > edits["substitutions"]
            ):
                raise ValueError("Inconsistent character edits")
            for key in counts:
                totals[key] += edits[key]
            missing += item["status"] == "missing"
        denominator = totals["reference_characters"]
        summary[engine] = {
            **totals,
            "cer": totals["edit_distance"] / denominator if denominator else None,
            "missing_regions": missing,
        }
    if summary != report["summary"]:
        raise ValueError("Region metrics mismatch")
    return summary


def audit_phases(report, prepared_manifest, prepared_hash, paired_inputs):
    from docintel.evaluation.phase_summary import summarize_phases

    if report["prepared_manifest_sha256"] != prepared_hash:
        raise ValueError("Phase prepared manifest hash mismatch")
    cohort = {
        row["sample"]: row["input_sha256"]
        for row in prepared_manifest["records"]
        if row["status"] == "prepared"
    }
    if cohort != paired_inputs:
        raise ValueError("Phase profile cohort mismatch")
    calculated = summarize_phases(
        report["paddle"],
        report["tesseract"],
        prepared_manifest,
        report["summary"]["repeat_rounds"],
    )
    if calculated != report["summary"]:
        raise ValueError("Phase profile summary mismatch")
    return calculated


def audit_native_workflow(report):
    if (
        report.get("report_type") != "native_workflow_check"
        or report.get("status") != "passed"
        or report.get("auth_mode") != "session"
    ):
        raise ValueError("Native session workflow not verified")
    checks = report["checks"]
    required = {
        "real_vie_eng_ocr",
        "both_document_schemas_real_pipeline",
        "pdf_native_raster_and_evidence",
        "explicit_review_null",
        "backend_confirmed_export",
        "two_owner_resource_isolation",
        "sqlite_persistence_after_restart",
    }
    if len(checks) != len(set(checks)) or len(checks) != 26 or not required <= set(checks):
        raise ValueError("Native workflow checks incomplete")
    commits = set()
    for key in (
        "native_run_metadata",
        "application_native_run_metadata",
        "pdf_native_run_metadata",
    ):
        metadata = report[key]
        if metadata.get("prediction_source") != "model" or not metadata.get(
            "engine_version", ""
        ).startswith("5."):
            raise ValueError("Native Tesseract metadata not verified")
        commits.add(metadata["git_commit"])
    if len(commits) != 1:
        raise ValueError("Native workflow source mismatch")
    return {"checks": len(checks), "source_commit": commits.pop(), "auth_mode": "session"}


def decision_status(paired_inputs):
    from document_pipeline.paddle_sample_inventory import SAMPLE_IDS

    missing = [sample for sample in SAMPLE_IDS if sample not in paired_inputs]
    return {
        "paired_samples": len(paired_inputs),
        "requested_samples": len(SAMPLE_IDS),
        "missing_samples": missing,
        "full_corpus": not missing,
        "independent_reviewer_reproduction": "pending",
        "owner_adoption_decision": "pending",
        "recommendation": "retain_tesseract_default_and_paddle_opt_in",
        "acceptance_complete": False,
    }


def audit_transcript_manifest(transcript, source_hash, paired_inputs):
    if transcript.get("version") != "development-regions-v1":
        raise ValueError("Unsupported transcript version")
    if transcript.get("source_manifest_sha256") != source_hash:
        raise ValueError("Transcript source manifest mismatch")
    expected = {f"{sample}.json" for sample in paired_inputs}
    if set(transcript["sha256"]) != expected:
        raise ValueError("Transcript sample coverage mismatch")
