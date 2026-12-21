import importlib.util

import pytest

from docintel.config import ROOT

SPEC = importlib.util.spec_from_file_location(
    "compare_paddle_samples", ROOT / "scripts/compare_paddle_samples.py"
)
assert SPEC and SPEC.loader
comparator = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(comparator)


def rows():
    return [{"sample": f"HD{i:02d}", "status": "missing"} for i in range(1, 11)]


def test_index_accepts_all_requested_samples_in_any_order():
    assert len(comparator.index_receipt({"results": rows()[::-1]})) == 10


@pytest.mark.parametrize("change", ["missing", "duplicate", "unknown"])
def test_index_rejects_incomplete_or_duplicate_sample_ids(change):
    entries = rows()
    if change == "missing":
        entries.pop()
    elif change == "duplicate":
        entries[-1] = entries[0]
    else:
        entries[-1]["sample"] = "HD11"
    with pytest.raises(ValueError, match="exactly once"):
        comparator.index_receipt({"results": entries})


def test_native_prediction_must_match_manifest_and_engine():
    digest = "a" * 64
    row = {
        "input_sha256": digest,
        "prediction": {
            "document_type": "hoa_don",
            "metadata": {
                "engine": "paddleocr",
                "prediction_source": "model",
                "input_sha256": digest,
            },
        },
    }
    assert comparator.check_native_prediction(row, "HD01", "paddleocr", digest)
    with pytest.raises(ValueError, match="Input mismatch"):
        comparator.check_native_prediction(row, "HD01", "paddleocr", "b" * 64)
    with pytest.raises(ValueError, match="Native engine"):
        comparator.check_native_prediction(row, "HD01", "tesseract", digest)
    row["prediction"]["metadata"]["prediction_source"] = "fixture"
    with pytest.raises(ValueError, match="Native engine"):
        comparator.check_native_prediction(row, "HD01", "paddleocr", digest)


def test_receipt_manifest_identity_is_checked(tmp_path):
    (tmp_path / "manifest.json").write_text("{}", encoding="utf-8")
    receipt = {"dataset": "synthetic-v1", "engine": "paddleocr", "manifest_sha256": "wrong"}
    with pytest.raises(ValueError, match="manifest hash"):
        comparator.check_receipt_dataset(receipt, "paddleocr", tmp_path, "synthetic-v1")


def test_field_values_reject_duplicate_fields_and_boolean_amount():
    values = [
        {"field_id": field, "normalized_value": 100 if field == "total_amount" else "value"}
        for field in comparator.FIELDS
    ]
    assert comparator.field_values({"fields": values})["total_amount"] == 100
    with pytest.raises(ValueError, match="exactly five"):
        comparator.field_values({"fields": values + [values[0]]})
    next(field for field in values if field["field_id"] == "total_amount")["normalized_value"] = (
        True
    )
    with pytest.raises(ValueError, match="Invalid field value type"):
        comparator.field_values({"fields": values})


def test_labels_reject_wrong_identity_even_when_hash_matches(tmp_path):
    import hashlib
    import json

    (tmp_path / "expected").mkdir()
    content = json.dumps({"sample_id": "HD02", "data_origin": "synthetic"}).encode()
    path = tmp_path / "expected/HD01.json"
    path.write_bytes(content)
    manifest = {"sha256": {"expected/HD01.json": hashlib.sha256(content).hexdigest()}}
    with pytest.raises(ValueError, match="Label identity"):
        comparator.read_labels(tmp_path, "HD01", manifest)


def test_pair_configuration_rejects_different_preprocessing_and_source_frame():
    import copy

    left = {
        "image_width": 100,
        "image_height": 200,
        "metadata": {
            "config_sha256": "a" * 64,
            "rules_sha256": "b" * 64,
            "config": {"scale": 1},
            "preprocessing": {"rotation": 0},
        },
    }
    right = copy.deepcopy(left)
    comparator.check_pair_configuration(left, right, "HD01")
    right["metadata"]["preprocessing"]["rotation"] = 90
    with pytest.raises(ValueError, match="preprocessing"):
        comparator.check_pair_configuration(left, right, "HD01")
    right = copy.deepcopy(left)
    right["image_width"] = 200
    with pytest.raises(ValueError, match="Source frame mismatch"):
        comparator.check_pair_configuration(left, right, "HD01")


@pytest.mark.parametrize(
    "prediction,expected,status",
    [
        ("001", "001", "correct"),
        ("1", "001", "wrong"),
        (0, 0, "correct"),
        (None, 0, "missing"),
        (None, None, "absent_agreement"),
        ("unexpected", None, "false_positive"),
    ],
)
def test_classify_preserves_zero_leading_zero_and_absent_label(prediction, expected, status):
    assert comparator.classify_field(prediction, expected) == status


def test_coverage_preserves_failed_and_missing_runs_outside_paired_denominator():
    result = [
        {"sample": "HD01", "fields": {}},
        {"sample": "HD02", "paddle": "failed", "tesseract": "inferred"},
        {"sample": "HD03", "paddle": "missing", "tesseract": "missing"},
    ]
    coverage = comparator.paired_coverage(result)
    assert coverage["paired_count"] == 1
    assert coverage["paired_field_count"] == 5
    assert coverage["requested_samples"] == 10
    assert coverage["unpaired"] == result[1:]
    assert not coverage["complete"]


def test_disagreements_keep_sample_and_field_without_counting_both_missing():
    result = [
        {
            "sample": "HD01",
            "fields": {
                "invoice_number": {"paddle": "correct", "tesseract": "wrong"},
                "invoice_date": {"paddle": "missing", "tesseract": "missing"},
            },
        },
        {"sample": "HD02", "paddle": "missing", "tesseract": "missing"},
    ]
    assert comparator.field_disagreements(result) == [
        {
            "sample": "HD01",
            "field": "invoice_number",
            "paddle": "correct",
            "tesseract": "wrong",
        }
    ]


@pytest.mark.parametrize(
    "field,expected,paddle,tesseract,outcomes,disagrees",
    [
        ("invoice_number", "00004", "WRONG-P", "WRONG-T", ("wrong", "wrong"), True),
        ("invoice_number", None, "WRONG-P", "WRONG-T", ("false_positive", "false_positive"), True),
        ("invoice_number", "00004", "WRONG", "WRONG", ("wrong", "wrong"), False),
        ("invoice_number", None, None, None, ("absent_agreement", "absent_agreement"), False),
        ("total_amount", 0, None, 0, ("missing", "correct"), True),
        ("total_amount", 100, 0, 1, ("wrong", "wrong"), True),
    ],
)
def test_native_pair_comparator_lists_value_disagreements_even_with_equal_outcomes(
    tmp_path, field, expected, paddle, tesseract, outcomes, disagrees
):
    import hashlib
    import json

    sample = "HD04"
    digest = "a" * 64
    values = {
        "invoice_number": "00004",
        "invoice_date": "2026-01-01",
        "seller_name": "Synthetic seller",
        "total_amount": 0,
        "currency": "VND",
    }
    values[field] = expected
    label = json.dumps({"sample_id": sample, "data_origin": "synthetic", "data": values}).encode()
    (tmp_path / "expected").mkdir()
    (tmp_path / "expected/HD04.json").write_bytes(label)
    manifest = {
        "version": "synthetic-v1",
        "sha256": {
            "images/HD04.png": digest,
            "expected/HD04.json": hashlib.sha256(label).hexdigest(),
        },
    }
    (tmp_path / "manifest.json").write_text(json.dumps(manifest), encoding="utf-8")

    def receipt(engine, value):
        predictions = dict(values)
        predictions[field] = value
        entries = rows()
        entries[3] = {
            "sample": sample,
            "status": "inferred",
            "input_sha256": digest,
            "prediction": {
                "document_type": "hoa_don",
                "image_width": 100,
                "image_height": 200,
                "metadata": {
                    "engine": engine,
                    "engine_version": "5.5.0" if engine == "tesseract" else "3.6.0",
                    "prediction_source": "model",
                    "input_sha256": digest,
                    "config_sha256": "b" * 64,
                    "rules_sha256": "c" * 64,
                    "config": {"scale": 1},
                    "preprocessing": {"rotation": 0},
                },
                "fields": [
                    {"field_id": name, "normalized_value": item}
                    for name, item in predictions.items()
                ],
            },
        }
        return {"dataset": "synthetic-v1", "engine": engine, "results": entries}

    result = comparator.compare(
        receipt("paddleocr", paddle), receipt("tesseract", tesseract), tmp_path
    )
    row = result[3]
    assert row["fields"][field] == dict(zip(("paddle", "tesseract"), outcomes, strict=True))
    assert (field in row["value_disagreements"]) is disagrees
    assert bool(comparator.field_disagreements(result)) is disagrees
    assert comparator.paired_coverage(result)["paired_field_count"] == 5
    metrics = comparator.summarize(result)
    for engine, outcome in zip(("paddle", "tesseract"), outcomes, strict=True):
        assert metrics[engine]["by_field"][field] == {outcome: 1}
