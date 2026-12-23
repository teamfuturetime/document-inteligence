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


def test_coverage_rejects_missing_id_mismatch():
    d = {
        "decision": {
            "paired_samples": 1,
            "requested_samples": 2,
            "full_corpus": False,
            "missing_samples": ["HD02"],
        }
    }
    f = {
        "coverage": {
            "requested_samples": 2,
            "paired_count": 1,
            "paired_field_count": 5,
            "complete": False,
            "unpaired": [{"sample": "HD02"}],
        }
    }
    audit.check_coverage(d, f)
    f["coverage"]["unpaired"][0]["sample"] = "HD03"
    with pytest.raises(ValueError, match="cohort"):
        audit.check_coverage(d, f)


def test_fields_rejects_changed_metrics():
    d = {"comparison": {"metrics": {"paddle": 1}, "field_instances": 5, "paired_images": 1}}
    f = {"metrics": {"paddle": 1}, "coverage": {"paired_field_count": 5, "paired_count": 1}}
    audit.check_fields(d, f)
    f["metrics"] = {"paddle": 2}
    with pytest.raises(ValueError, match="metrics"):
        audit.check_fields(d, f)
