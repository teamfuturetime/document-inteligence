import json

import pytest
from pydantic import ValidationError

from document_pipeline.paddle import PaddleResult


def payload():
    return {
        "lines": [
            {"text": "Hóa đơn", "polygon": [[1, 1], [10, 1], [10, 5], [1, 5]], "confidence": None}
        ],
        "versions": {"paddleocr": "3.6.0", "paddlepaddle": "3.3.1", "paddlex": "3.6.0"},
    }


def test_preserves_raw_polygon_and_unknown_confidence():
    result = PaddleResult.model_validate_json(json.dumps(payload()))
    assert result.lines[0].polygon == ((1.0, 1.0), (10.0, 1.0), (10.0, 5.0), (1.0, 5.0))
    assert result.lines[0].text == "Hóa đơn"
    assert result.lines[0].confidence is None


@pytest.mark.parametrize("field,value", [("confidence", 1.01), ("text", ""), ("polygon", [[0, 0]])])
def test_rejects_malformed_raw_lines(field, value):
    data = payload()
    data["lines"][0][field] = value
    with pytest.raises(ValidationError):
        PaddleResult.model_validate_json(json.dumps(data))
