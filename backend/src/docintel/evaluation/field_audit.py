"""Post-inference verification of a frozen five-field comparison."""


def verify_receipt_binding(report, paddle_hash, tesseract_hash):
    if report.get("receipt_sha256") != {"paddle": paddle_hash, "tesseract": tesseract_hash}:
        raise ValueError("Comparison receipt hash mismatch")


def verify_native_header(receipt, engine, version, source_hash):
    if receipt.get("engine") != engine or receipt.get("dataset") != version:
        raise ValueError("Native engine or dataset mismatch")
    if receipt.get("manifest_sha256") != source_hash:
        raise ValueError("Native manifest hash mismatch")


def verify_inventory(receipt, inventory_statuses):
    from document_pipeline.paddle_sample_inventory import SAMPLE_IDS

    rows = receipt["results"]
    if sorted(row["sample"] for row in rows) != list(SAMPLE_IDS):
        raise ValueError("Native sample coverage mismatch")
    attempted = {"inferred", "failed", "invalid_engine", "invalid_evidence"}
    for row in rows:
        status = inventory_statuses[row["sample"]]
        if row["status"] not in (attempted if status == "verified" else {status}):
            raise ValueError(f"Native status does not match inventory: {row['sample']}")


def verify_native_coverage(receipt):
    from collections import Counter

    rows = receipt["results"]
    counts = dict(Counter(row["status"] for row in rows))
    coverage = receipt["coverage"]
    if coverage["status_counts"] != counts:
        raise ValueError("Native status counts mismatch")
    complete = len(rows) == 10 and counts == {"inferred": 10}
    if coverage.get("requested") != len(rows) or coverage.get("inferred") != counts.get(
        "inferred", 0
    ):
        raise ValueError("Native requested or inferred denominator mismatch")
    if receipt["complete"] != complete or coverage.get("complete") != complete:
        raise ValueError("Native completion mismatch")


def verify_field_rows(report, expected_rows):
    actual_rows = report["results"]
    if [row["sample"] for row in actual_rows] != [row["sample"] for row in expected_rows]:
        raise ValueError("Comparison sample order or coverage mismatch")
    for actual, expected in zip(actual_rows, expected_rows, strict=True):
        if actual != expected:
            raise ValueError(f"Recomputed comparison row mismatch: {expected['sample']}")


def verify_comparison_coverage(report, expected_coverage):
    if (
        report["paired_count"] != expected_coverage["paired_count"]
        or report["coverage"] != expected_coverage
    ):
        raise ValueError("Recomputed comparison coverage mismatch")


def verify_comparison_summary(report, expected_metrics, expected_disagreements):
    if report["metrics"] != expected_metrics:
        raise ValueError("Recomputed field metrics mismatch")
    if report["disagreements"] != expected_disagreements:
        raise ValueError("Recomputed field disagreements mismatch")
