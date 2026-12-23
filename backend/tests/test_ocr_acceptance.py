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


def test_regions_rejects_missing_outcome():
    s = {"paired_regions": 2, "ambiguous_regions": 1}
    r = {
        "summary": s,
        "outcome_counts": {"paddle_better": 1, "tesseract_better": 1, "equal": 0, "ambiguous": 1},
        "by_sample": {"HD04": {"paired_regions": 2}},
    }
    audit.check_regions({"regions": s}, r)
    r["outcome_counts"]["ambiguous"] = 0
    with pytest.raises(ValueError, match="denominator"):
        audit.check_regions({"regions": s}, r)


def test_resource_observations_must_match_cohort():
    d = {
        "decision": {"paired_samples": 3, "full_corpus": False},
        "performance": {"sample_count": 3, "complete": False},
        "phases": {
            "sample_count": 3,
            "complete": False,
            "repeat_rounds": 3,
            "phases": {"first": {"paired_observations": 3}, "repeat": {"paired_observations": 9}},
        },
    }
    audit.check_resources(d)
    d["phases"]["phases"]["repeat"]["paired_observations"] = 8
    with pytest.raises(ValueError, match="denominator"):
        audit.check_resources(d)


def test_verified_evidence_does_not_imply_acceptance():
    d = {
        "decision": {
            "full_corpus": False,
            "independent_reviewer_reproduction": "pending",
            "owner_adoption_decision": "pending",
            "acceptance_complete": False,
            "missing_samples": ["HD01"],
        }
    }
    result = audit.acceptance_gates(d)
    assert result["evidence_verified"] and not result["acceptance_complete"]
    assert not any(result["gates"].values())


def test_acceptance_rejects_binding_before_any_aggregate():
    with pytest.raises(ValueError, match="Native receipt"):
        audit.verify_acceptance(
            {"receipt_sha256": {"paddle": "p", "tesseract": "t"}},
            {"receipt_sha256": {}},
            {"receipt_sha256": {}},
        )


def test_strict_exit_distinguishes_partial_evidence():
    assert audit.acceptance_exit_code({"acceptance_complete": False}, True) == 2
    assert audit.acceptance_exit_code({"acceptance_complete": False}, False) == 0
    assert audit.acceptance_exit_code({"acceptance_complete": True}, True) == 0


@pytest.mark.parametrize("engine", [None, "tesseract"])
def test_resource_rounds_reject_forged_first_phases(engine):
    rows = [
        {"engine": name, "round": i, "phase": "first" if i == 0 else "repeat"}
        for name in ("paddleocr", "tesseract")
        for i in range(4)
    ]
    summary = {
        "valid_rounds": [0, 1, 2, 3],
        **{
            name: {"repeat_rounds": 3, "first_wall_seconds": 1, "wall_seconds_mean": 1}
            for name in ("paddleocr", "tesseract")
        },
    }
    audit.check_resource_rounds(rows, summary)
    for row in rows:
        if engine is None or row["engine"] == engine:
            row["phase"] = "first"
    with pytest.raises(ValueError, match="phase mismatch"):
        audit.check_resource_rounds(rows, summary)


def test_resource_rounds_reject_missing_repeat_summary():
    rows = [
        {"engine": name, "round": i, "phase": "first" if i == 0 else "repeat"}
        for name in ("paddleocr", "tesseract")
        for i in range(4)
    ]
    summary = {
        "valid_rounds": [0, 1, 2, 3],
        **{
            name: {"repeat_rounds": 3, "first_wall_seconds": 1, "wall_seconds_mean": 1}
            for name in ("paddleocr", "tesseract")
        },
    }
    summary["tesseract"]["repeat_rounds"] = 0
    with pytest.raises(ValueError, match="repeat summary"):
        audit.check_resource_rounds(rows, summary)
