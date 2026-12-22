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
