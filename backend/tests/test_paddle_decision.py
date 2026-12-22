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
        prediction={"metadata": {"input_sha256": "a", "prediction_source": "model"}},
    )
    receipt = {"dataset": "synthetic-v1", "engine": "paddleocr", "results": rows}
    assert decision.native_inputs(receipt, "paddleocr", manifest) == {"HD04": "a"}
    rows[3]["prediction"]["metadata"]["prediction_source"] = "fixture"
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
