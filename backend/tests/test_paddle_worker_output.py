import importlib.util

import pytest

from docintel.config import ROOT

SPEC = importlib.util.spec_from_file_location("paddle_output", ROOT / "pipeline/paddle/output.py")
assert SPEC and SPEC.loader
module = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(module)


def test_no_text_is_empty_success():
    assert module.serialize_result({"rec_texts": [], "rec_polys": [], "rec_scores": []}) == []


def test_missing_score_is_not_fabricated():
    result = module.serialize_result(
        {"rec_texts": ["Hóa đơn"], "rec_polys": [[[0, 0], [5, 0], [5, 4], [0, 4]]]}
    )
    assert result[0]["confidence"] is None
    assert result[0]["text"] == "Hóa đơn"


def test_different_lengths_do_not_silently_drop_lines():
    with pytest.raises(ValueError, match="Inconsistent"):
        module.serialize_result({"rec_texts": ["line"], "rec_polys": [], "rec_scores": [0.8]})
