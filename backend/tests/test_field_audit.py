import pytest

from docintel.evaluation import field_audit as audit


def test_report_requires_exact_ordered_receipt_hashes():
    report = {"receipt_sha256": {"paddle": "a", "tesseract": "b"}}
    audit.verify_receipt_binding(report, "a", "b")
    with pytest.raises(ValueError, match="receipt hash"):
        audit.verify_receipt_binding(report, "b", "a")
