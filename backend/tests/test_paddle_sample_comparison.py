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
