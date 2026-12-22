from docintel.evaluation.region_metrics import region_text


def token(identifier, text, box):
    return {"token_id": identifier, "text": text, "box": box}


def test_region_text_preserves_source_order_without_splitting_spans():
    tokens = [
        token("b", "hàng", [40, 10, 60, 20]),
        token("outside", "different", [100, 10, 120, 20]),
        token("a", "Cửa", [10, 10, 30, 20]),
    ]
    result = region_text(tokens, [0, 0, 80, 30])
    assert result == {
        "text": "Cửa hàng",
        "token_ids": ["a", "b"],
        "ambiguous_token_ids": [],
        "status": "matched",
    }


def test_boundary_spanning_line_is_ambiguous_not_cropped():
    result = region_text([token("line", "Số 00001 Ngày 01/01", [1, 1, 150, 20])], [0, 0, 80, 30])
    assert result["status"] == "ambiguous"
    assert result["ambiguous_token_ids"] == ["line"]
    assert result["text"] == ""


def test_no_region_tokens_is_explicitly_missing():
    assert region_text([], [0, 0, 80, 30])["status"] == "missing"
