import pytest

from docintel.evaluation import field_audit as audit


def test_report_requires_exact_ordered_receipt_hashes():
    report = {"receipt_sha256": {"paddle": "a", "tesseract": "b"}}
    audit.verify_receipt_binding(report, "a", "b")
    with pytest.raises(ValueError, match="receipt hash"):
        audit.verify_receipt_binding(report, "b", "a")


@pytest.mark.parametrize(
    "key,value", [("engine", "other"), ("dataset", "other"), ("manifest_sha256", None)]
)
def test_native_header_rejects_identity_mutation(key, value):
    receipt = {"engine": "paddleocr", "dataset": "synthetic-v1", "manifest_sha256": "source"}
    audit.verify_native_header(receipt, "paddleocr", "synthetic-v1", "source")
    receipt[key] = value
    with pytest.raises(ValueError, match="mismatch"):
        audit.verify_native_header(receipt, "paddleocr", "synthetic-v1", "source")


def test_inventory_cannot_promote_missing_sample_to_inference():
    statuses = {f"HD{i:02d}": "missing" for i in range(1, 11)}
    statuses["HD04"] = "verified"
    rows = [
        {"sample": sample, "status": "inferred" if status == "verified" else status}
        for sample, status in statuses.items()
    ]
    audit.verify_inventory({"results": rows}, statuses)
    rows[0]["status"] = "inferred"
    with pytest.raises(ValueError, match="inventory"):
        audit.verify_inventory({"results": rows}, statuses)


def test_native_counts_and_completion_must_match_receipt_rows():
    receipt = {
        "results": [{"status": "inferred"}, {"status": "missing"}],
        "coverage": {
            "status_counts": {"inferred": 1, "missing": 1},
            "requested": 2,
            "inferred": 1,
            "complete": False,
        },
        "complete": False,
    }
    audit.verify_native_coverage(receipt)
    receipt["complete"] = True
    with pytest.raises(ValueError, match="completion"):
        audit.verify_native_coverage(receipt)
    receipt["complete"] = False
    receipt["coverage"]["status_counts"]["inferred"] = 2
    with pytest.raises(ValueError, match="status counts"):
        audit.verify_native_coverage(receipt)


def test_self_consistent_changed_field_outcome_and_unpaired_status_are_rejected():
    expected = [
        {"sample": "HD01", "paddle": "missing", "tesseract": "missing"},
        {
            "sample": "HD04",
            "fields": {"invoice_number": {"paddle": "correct", "tesseract": "wrong"}},
            "value_disagreements": ["invoice_number"],
        },
    ]
    from copy import deepcopy

    report = {"results": deepcopy(expected)}
    audit.verify_field_rows(report, expected)
    report["results"][1]["fields"]["invoice_number"]["paddle"] = "wrong"
    with pytest.raises(ValueError, match="HD04"):
        audit.verify_field_rows(report, expected)
    report["results"] = deepcopy(expected)
    report["results"][0]["paddle"] = "failed"
    with pytest.raises(ValueError, match="HD01"):
        audit.verify_field_rows(report, expected)


def test_comparison_coverage_rejects_falsely_complete_or_removed_unpaired_samples():
    from copy import deepcopy

    coverage = {
        "paired_count": 1,
        "paired_field_count": 5,
        "complete": False,
        "unpaired": [{"sample": "HD01"}],
    }
    report = {"paired_count": 1, "coverage": deepcopy(coverage)}
    audit.verify_comparison_coverage(report, coverage)
    report["coverage"]["unpaired"] = []
    with pytest.raises(ValueError, match="coverage mismatch"):
        audit.verify_comparison_coverage(report, coverage)


def test_summary_requires_metrics_and_disagreements():
    metrics = {"paddle": {"overall": {"correct": 1}}}
    disagreements = [{"sample": "HD04", "field": "invoice_number"}]
    report = {"metrics": metrics, "disagreements": disagreements}
    audit.verify_comparison_summary(report, metrics, disagreements)
    with pytest.raises(ValueError, match="disagreements"):
        audit.verify_comparison_summary(report, metrics, [])
    with pytest.raises(ValueError, match="metrics"):
        audit.verify_comparison_summary(report, {}, disagreements)


def test_native_coverage_checks_repeated_denominator_fields():
    receipt = {
        "results": [{"status": "missing"}],
        "coverage": {
            "status_counts": {"missing": 1},
            "requested": 1,
            "inferred": 0,
            "complete": False,
        },
        "complete": False,
    }
    audit.verify_native_coverage(receipt)
    receipt["coverage"]["inferred"] = 1
    with pytest.raises(ValueError, match="denominator"):
        audit.verify_native_coverage(receipt)
