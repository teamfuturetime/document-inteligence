import importlib.util
import json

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
