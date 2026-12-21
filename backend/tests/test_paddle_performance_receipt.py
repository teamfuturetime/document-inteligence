import importlib.util
import json

import pytest

from docintel.config import ROOT

SPEC = importlib.util.spec_from_file_location(
    "measure_paddle_performance", ROOT / "scripts/measure_paddle_performance.py"
)
assert SPEC and SPEC.loader
performance = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(performance)


def test_receipt_status_distinguishes_partial_work_from_complete(tmp_path):
    path = tmp_path / "receipt.json"
    rows = [{"sample": f"HD{i:02d}", "status": "missing"} for i in range(1, 11)]
    rows[0].update(status="inferred", input_sha256="a" * 64)
    path.write_text(json.dumps({"engine": "paddleocr", "results": rows}), encoding="utf-8")
    result = performance.inspect_receipt(path, "paddleocr")
    assert result["receipt_status"] == "partial"
    assert result["inferred_inputs"] == {"HD01": "a" * 64}
    assert result["sample_statuses"]["HD10"] == "missing"
    assert len(result["receipt_sha256"]) == 64
    assert performance.inspect_receipt(path, "tesseract")["receipt_status"] == "invalid"
    assert (
        performance.inspect_receipt(tmp_path / "missing.json", "paddleocr")["receipt_status"]
        == "missing"
    )


def measurement(engine, index, inputs, seconds=2, exit_code=0):
    return {
        "engine": engine,
        "round": index,
        "phase": "repeat",
        "exit_code": exit_code,
        "inferred_inputs": inputs,
        "wall_seconds": seconds,
        "sampled_cpu_seconds": seconds,
        "sampled_peak_tree_rss_bytes": 100,
    }


def test_summary_counts_only_successful_comparable_pairs():
    inputs = {"HD01": "a"}
    rows = [
        measurement("tesseract", 1, inputs, 2),
        measurement("paddleocr", 1, inputs, 5),
        measurement("tesseract", 2, inputs),
        measurement("paddleocr", 2, {"HD02": "b"}),
        measurement("tesseract", 3, inputs),
        measurement("paddleocr", 3, inputs, exit_code=1),
    ]
    result = performance.summarize_pairs(rows)
    assert result["valid_rounds"] == [1]
    assert [r["reason"] for r in result["rejected_rounds"]] == [
        "unpaired_inputs",
        "failed_or_empty",
    ]
    assert result["sample_count"] == 1
    assert result["paddleocr"]["wall_seconds_mean"] == 5


@pytest.mark.parametrize("value", [0, -1, float("nan"), float("inf"), True, None])
def test_invalid_resource_observations_are_not_counted(value):
    row = measurement("paddleocr", 1, {"HD01": "a"})
    row["sampled_peak_tree_rss_bytes"] = value
    assert not performance.valid_resource_observation(row)


def test_duplicate_engine_measurements_are_rejected():
    row = measurement("paddleocr", 1, {"HD01": "a"})
    with pytest.raises(ValueError, match="Duplicate engine"):
        performance.summarize_pairs([row, row])


def test_timeout_is_rejected_even_if_process_returns_zero():
    inputs = {"HD01": "a"}
    tesseract = measurement("tesseract", 1, inputs)
    paddle = measurement("paddleocr", 1, inputs)
    paddle["timed_out"] = True
    summary = performance.summarize_pairs([tesseract, paddle])
    assert summary["valid_rounds"] == []
    assert summary["rejected_rounds"] == [{"round": 1, "reason": "failed_or_empty"}]


def test_full_measurement_requires_all_ten_inputs_initial_and_three_repeats():
    inputs = {f"HD{i:02d}": str(i) for i in range(1, 11)}
    rows = [
        measurement(engine, index, inputs)
        for index in range(4)
        for engine in ("paddleocr", "tesseract")
    ]
    for row in rows[:2]:
        row["phase"] = "first"
    assert performance.summarize_pairs(rows)["complete"]
    assert not performance.summarize_pairs(rows[:-2])["complete"]


def test_different_failure_statuses_cannot_be_compared():
    inputs = {"HD01": "a"}
    tesseract = measurement("tesseract", 1, inputs)
    paddle = measurement("paddleocr", 1, inputs)
    tesseract["sample_statuses"] = {"HD01": "inferred", "HD02": "missing"}
    paddle["sample_statuses"] = {"HD01": "inferred", "HD02": "failed"}
    assert performance.summarize_pairs([tesseract, paddle])["valid_rounds"] == []


def test_model_directory_size_distinguishes_missing_from_empty(tmp_path):
    assert performance.size_bytes(tmp_path / "missing") is None
    assert performance.size_bytes(tmp_path) == 0
    (tmp_path / "weight").write_bytes(b"1234")
    assert performance.size_bytes(tmp_path) == 4


def test_changed_native_model_or_configuration_invalidates_repeat_pair():
    inputs = {"HD01": "a"}
    rows = [
        measurement(engine, index, inputs)
        for index in (1, 2)
        for engine in ("paddleocr", "tesseract")
    ]
    rows[0]["native_provenance"] = {"HD01": {"engine_version": "old"}}
    rows[2]["native_provenance"] = {"HD01": {"engine_version": "new"}}
    result = performance.summarize_pairs(rows)
    assert result["valid_rounds"] == [1]
    assert result["rejected_rounds"] == [{"round": 2, "reason": "changed_native_provenance"}]
