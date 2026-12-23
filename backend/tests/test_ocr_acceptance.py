import pytest

from docintel.evaluation import ocr_acceptance as audit


def test_cross_binding_rejects_distinct_packets():
    d = {
        "receipt_sha256": {
            "paddle": "p",
            "tesseract": "t",
            "comparison": "c",
            "regions": "r",
            "transcript-manifest": "m",
        }
    }
    f = {
        "receipt_sha256": {"paddle": "p", "tesseract": "t"},
        "comparison_sha256": "c",
        "source_manifest_sha256": "s",
    }
    r = {
        "receipt_sha256": {"paddleocr": "p", "tesseract": "t"},
        "region_report_sha256": "r",
        "transcript_manifest_sha256": "m",
        "source_manifest_sha256": "s",
    }
    audit.check_bindings(d, f, r)
    r["region_report_sha256"] = "other"
    with pytest.raises(ValueError, match="cross-binding"):
        audit.check_bindings(d, f, r)
