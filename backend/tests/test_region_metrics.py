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


def test_character_edits_keep_vietnamese_accents_and_case():
    from docintel.evaluation.region_metrics import character_edits

    edits = character_edits("Đơn", "Don")
    assert edits["edit_distance"] == 2
    assert edits["accent_only_substitutions"] == 2
    assert character_edits("Mẫu", "Ma\u0302\u0303u")["edit_distance"] == 0
    assert character_edits("VND", "vnd")["accent_only_substitutions"] == 0


def test_character_edits_count_missing_zero_and_insertions():
    from docintel.evaluation.region_metrics import character_edits

    assert character_edits("001", "01")["deletions"] == 1
    assert character_edits("0", "")["deletions"] == 1
    assert character_edits("A", "AB")["insertions"] == 1
    assert character_edits("A B", "A   B")["edit_distance"] == 0


def test_paired_region_metrics_count_missing_as_deletion_and_exclude_ambiguous():
    from docintel.evaluation.region_metrics import compare_region, summarize_regions

    region = {"region_id": "number", "box": [0, 0, 80, 30], "text": "001"}
    first = compare_region(
        region,
        {
            "paddleocr": {"tokens": []},
            "tesseract": {"tokens": [token("a", "001", [1, 1, 20, 20])]},
        },
    )
    ambiguous = compare_region(
        region,
        {
            "paddleocr": {"tokens": [token("a", "001 next", [1, 1, 100, 20])]},
            "tesseract": {"tokens": []},
        },
    )
    summary = summarize_regions([first, ambiguous])
    assert summary["paired_regions"] == 1
    assert summary["ambiguous_regions"] == 1
    assert summary["paddleocr"]["cer"] == 1
    assert summary["paddleocr"]["missing_regions"] == 1
    assert summary["tesseract"]["cer"] == 0


def test_native_receipt_reader_rejects_ambiguous_or_oversized_json(tmp_path, monkeypatch):
    import pytest

    from docintel.evaluation import region_metrics

    path = tmp_path / "receipt.json"
    path.write_bytes(b'{"engine":"paddleocr"}')
    assert region_metrics.load_native_receipt(path)[1] == {"engine": "paddleocr"}
    for invalid in (b'{"engine":1,"engine":2}', b'{"time":NaN}', b"[]"):
        path.write_bytes(invalid)
        with pytest.raises(ValueError):
            region_metrics.load_native_receipt(path)
    monkeypatch.setattr(region_metrics, "MAX_RECEIPT_BYTES", 1)
    with pytest.raises(ValueError, match="byte budget"):
        region_metrics.load_native_receipt(path)


def test_source_token_validation_rejects_duplicate_and_outside_tokens():
    import pytest

    from docintel.evaluation.region_metrics import validate_source_tokens

    valid = token("a", "hello", [0, 0, 20, 20])
    validate_source_tokens([valid], 20, 20)
    with pytest.raises(ValueError, match="duplicate"):
        validate_source_tokens([valid, valid], 20, 20)
    with pytest.raises(ValueError, match="outside"):
        validate_source_tokens([token("b", "x", [0, 0, 21, 20])], 20, 20)


def test_source_token_geometry_accepts_native_fractional_coordinates():
    import pytest

    from docintel.evaluation.region_metrics import validate_source_tokens

    validate_source_tokens([token("a", "x", [0.5, 1.5, 5.25, 6.0])], 10, 10)
    with pytest.raises(ValueError, match="coordinates"):
        validate_source_tokens([token("b", "x", [0, 0, float("nan"), 5])], 10, 10)


def test_per_sample_summary_preserves_unavailable_annotation_denominator():
    from docintel.evaluation.region_metrics import compare_region, summarize_sample_regions

    region = {"region_id": "number", "box": [0, 0, 30, 30], "text": "001"}
    row = compare_region(region, {"paddleocr": {"tokens": []}, "tesseract": {"tokens": []}})
    records = [
        {"sample_id": "HD04", "regions": [region]},
        {"sample_id": "HD09", "regions": [region]},
    ]
    result = summarize_sample_regions(records, [{"sample": "HD04", **row}])
    assert result["HD04"]["paired_regions"] == 1
    assert result["HD04"]["paddleocr"]["edit_distance"] == 3
    assert result["HD09"]["unavailable_regions"] == 1
    assert result["HD09"]["tesseract"]["cer"] is None


def test_region_outcomes_distinguish_both_winners_ties_and_ambiguous():
    from docintel.evaluation.region_metrics import paired_region_outcomes

    def row(name, paddle, tess):
        return {
            "sample": "HD04",
            "region_id": name,
            "paired_scorable": True,
            "engines": {
                "paddleocr": {"edits": {"edit_distance": paddle}},
                "tesseract": {"edits": {"edit_distance": tess}},
            },
        }

    cases = [row("number", 0, 1), row("seller", 2, 0), row("date", 0, 0)]
    cases.append({"sample": "HD04", "region_id": "total", "paired_scorable": False})
    outcomes = paired_region_outcomes(cases)
    assert [items[0]["region_id"] for items in outcomes.values()] == [
        "number",
        "seller",
        "date",
        "total",
    ]
