import hashlib

import pytest

from docintel.evaluation import paddle_decision as decision


def test_receipt_sha_uses_exact_bytes(tmp_path):
    path = tmp_path / "r.json"
    data = b'{"version":"v1"}\n'
    path.write_bytes(data)
    content, digest = decision.read_receipt(path)
    assert content == {"version": "v1"}
    assert digest == hashlib.sha256(data).hexdigest()


@pytest.mark.parametrize("data", [b'{"x":1,"x":2}', b'{"x":NaN}', b"[]"])
def test_rejects_ambiguous_or_non_object_receipts(tmp_path, data):
    path = tmp_path / "r.json"
    path.write_bytes(data)
    with pytest.raises(ValueError):
        decision.read_receipt(path)


def test_native_receipt_does_not_count_missing_samples_or_fixture():
    manifest = {"version": "synthetic-v1", "sha256": {"images/HD04.png": "a"}}
    rows = [{"sample": f"HD{i:02d}", "status": "missing"} for i in range(1, 11)]
    rows[3].update(
        status="inferred",
        input_sha256="a",
        prediction={
            "document_type": "hoa_don",
            "metadata": {"input_sha256": "a", "prediction_source": "model", "engine": "paddleocr"},
        },
    )
    receipt = {"dataset": "synthetic-v1", "engine": "paddleocr", "results": rows}
    assert decision.native_inputs(receipt, "paddleocr", manifest) == {"HD04": "a"}
    metadata = rows[3]["prediction"]["metadata"]
    metadata.update(engine="tesseract", engine_version="5.5.2")
    with pytest.raises(ValueError, match="engine or document provenance"):
        decision.native_inputs(receipt, "paddleocr", manifest)
    receipt["engine"] = "tesseract"
    del metadata["engine"]
    assert decision.native_inputs(receipt, "tesseract", manifest) == {"HD04": "a"}
    rows[3]["prediction"]["document_type"] = "don_de_nghi"
    with pytest.raises(ValueError, match="engine or document provenance"):
        decision.native_inputs(receipt, "tesseract", manifest)
    rows[3]["prediction"]["document_type"] = "hoa_don"
    receipt["engine"] = "paddleocr"
    metadata.update(engine="paddleocr", prediction_source="fixture")
    with pytest.raises(ValueError, match="prediction source"):
        decision.native_inputs(receipt, "paddleocr", manifest)


def test_comparison_audit_rejects_changed_denominator_or_counts():
    rows = [
        {"sample": f"HD{i:02d}", "paddle": "missing", "tesseract": "missing"} for i in range(1, 11)
    ]
    rows[3] = {
        "sample": "HD04",
        "fields": {
            field: {"paddle": "correct", "tesseract": "missing"} for field in decision.FIELDS
        },
    }
    report = {
        "receipt_sha256": {"paddle": "a", "tesseract": "b"},
        "results": rows,
        "paired_count": 1,
        "coverage": {"paired_field_count": 5},
        "metrics": {
            engine: {
                "overall": {status: 5},
                "by_field": {field: {status: 1} for field in decision.FIELDS},
            }
            for engine, status in (("paddle", "correct"), ("tesseract", "missing"))
        },
    }
    hashes = {"paddleocr": "a", "tesseract": "b"}
    assert decision.audit_comparison(report, hashes, {"HD04"})["field_instances"] == 5
    report["metrics"]["paddle"]["overall"]["correct"] = 6
    with pytest.raises(ValueError, match="metrics mismatch"):
        decision.audit_comparison(report, hashes, {"HD04"})


def test_resource_audit_rejects_mismatched_receipt_pair_and_cohort():
    hashes = {"paddleocr": "a", "tesseract": "b"}
    rows = [
        {
            "engine": engine,
            "round": index,
            "receipt_sha256": digest,
            "inferred_inputs": {"HD04": "x"},
        }
        for index in range(4)
        for engine, digest in hashes.items()
    ]
    summary = {"valid_rounds": [0, 1, 2, 3], "sample_count": 1}
    report = {"rows": rows, "paired_summary": summary}
    assert decision.audit_resource(report, hashes, {"HD04": "x"}, lambda _: summary) == summary
    rows[-1]["inferred_inputs"] = {"HD09": "y"}
    with pytest.raises(ValueError, match="cohort mismatch"):
        decision.audit_resource(report, hashes, {"HD04": "x"}, lambda _: summary)


def test_region_audit_rejects_inconsistent_character_edits():
    counts = {
        "reference_characters": 3,
        "substitutions": 1,
        "deletions": 0,
        "insertions": 0,
        "edit_distance": 1,
        "accent_only_substitutions": 1,
    }
    summary = {
        "annotated_regions": 1,
        "paired_regions": 1,
        "ambiguous_regions": 0,
        **{
            engine: {**counts, "cer": 1 / 3, "missing_regions": 0}
            for engine in ("paddleocr", "tesseract")
        },
    }
    hashes = {"paddleocr": "a", "tesseract": "b"}
    report = {
        "receipt_sha256": hashes,
        "transcript_manifest_sha256": "c",
        "annotated_samples": ["HD04"],
        "regions": [
            {
                "sample": "HD04",
                "region_id": "number",
                "paired_scorable": True,
                "reference": "abc",
                "source_box": [0, 0, 1, 1],
                "engines": {
                    engine: {"edits": dict(counts), "status": "matched"} for engine in hashes
                },
            }
        ],
        "summary": summary,
    }
    annotations = [
        {
            "sample_id": "HD04",
            "regions": [{"region_id": "number", "text": "abc", "box": [0, 0, 1, 1]}],
        }
    ]
    assert decision.audit_regions(report, hashes, "c", {"HD04"}, annotations) == summary
    report["regions"][0]["sample"] = "HD09"
    with pytest.raises(ValueError, match="annotation cohort"):
        decision.audit_regions(report, hashes, "c", {"HD04"}, annotations)
    report["regions"][0]["sample"] = "HD04"
    report["regions"][0]["region_id"] = "unknown"
    with pytest.raises(ValueError, match="annotation cohort"):
        decision.audit_regions(report, hashes, "c", {"HD04"}, annotations)
    report["regions"][0]["region_id"] = "number"
    report["regions"][0]["engines"]["paddleocr"]["edits"]["edit_distance"] = 0
    with pytest.raises(ValueError, match="Inconsistent"):
        decision.audit_regions(report, hashes, "c", {"HD04"}, annotations)


def test_phase_audit_rejects_wrong_prepared_manifest_and_cohort():
    report = {"prepared_manifest_sha256": "a"}
    with pytest.raises(ValueError, match="manifest hash"):
        decision.audit_phases(report, {}, "b", {})
    manifest = {"records": [{"sample": "HD04", "status": "prepared", "input_sha256": "x"}]}
    with pytest.raises(ValueError, match="cohort mismatch"):
        decision.audit_phases(report, manifest, "a", {"HD04": "y"})


def test_native_workflow_audit_rejects_fixture_and_missing_gate():
    report = {
        "report_type": "native_workflow_check",
        "status": "passed",
        "auth_mode": "session",
        "checks": ["real_vie_eng_ocr"] * 26,
    }
    with pytest.raises(ValueError, match="incomplete"):
        decision.audit_native_workflow(report)
    report["auth_mode"] = "local"
    with pytest.raises(ValueError, match="not verified"):
        decision.audit_native_workflow(report)


def test_decision_status_does_not_infer_adoption_or_review_from_data():
    missing = decision.decision_status({"HD04": "a", "HD09": "b", "HD10": "c"})
    assert missing["paired_samples"] == 3
    assert missing["missing_samples"] == ["HD01", "HD02", "HD03", "HD05", "HD06", "HD07", "HD08"]
    full = decision.decision_status({f"HD{i:02d}": str(i) for i in range(1, 11)})
    assert full["full_corpus"]
    assert not full["acceptance_complete"]
    assert full["independent_reviewer_reproduction"] == "pending"


def test_transcript_manifest_requires_source_and_exact_paired_coverage():
    transcript = {
        "version": "development-regions-v1",
        "source_manifest_sha256": "source",
        "sha256": {"HD04.json": "a"},
    }
    decision.audit_transcript_manifest(transcript, "source", {"HD04": "x"})
    with pytest.raises(ValueError, match="source manifest mismatch"):
        decision.audit_transcript_manifest(transcript, "other", {"HD04": "x"})
    with pytest.raises(ValueError, match="coverage mismatch"):
        decision.audit_transcript_manifest(transcript, "source", {"HD09": "y"})
