import pytest

from document_pipeline import paddle_evidence
from document_pipeline.errors import PipelineError
from document_pipeline.extraction import extract
from document_pipeline.paddle import PaddleLine, PaddleResult
from document_pipeline.paddle_evidence import source_tokens
from document_pipeline.preprocessing import PreparedImage


def line(text="Hóa đơn", polygon=((1.0, 2.0), (9.0, 2.0), (9.0, 5.0), (1.0, 5.0)), score=0.8):
    return PaddleLine(text=text, polygon=polygon, confidence=score)


def result(*lines):
    return PaddleResult(lines=lines, versions={})


def test_preserve_line_geometry_and_unknown_score():
    page = PreparedImage(b"", 20, 20, 10, 10, {"rotation": 0})
    first, second = source_tokens(result(line(score=None), line("Mã 001")), page)
    assert first.box == (2.0, 4.0, 18.0, 10.0)
    assert first.text == "Hóa đơn"
    assert first.confidence is None
    assert second.confidence == 0.8
    assert [x.token_id for x in (first, second)] == ["paddle-line-1", "paddle-line-2"]
    assert first.line_id == first.token_id


@pytest.mark.parametrize(
    "polygon",
    [
        ((-1.0, 1.0), (9.0, 1.0), (9.0, 5.0), (1.0, 5.0)),
        ((1.0, 1.0), (11.0, 1.0), (9.0, 5.0), (1.0, 5.0)),
        ((1.0, 1.0), (1.0, 1.0), (9.0, 5.0), (1.0, 5.0)),
        ((1.0, 1.0), (9.0, 5.0), (9.0, 1.0), (1.0, 5.0)),
    ],
)
def test_reject_invalid_polygon_before_clamping(polygon):
    page = PreparedImage(b"", 20, 20, 10, 10, {"rotation": 0})
    with pytest.raises(PipelineError) as error:
        source_tokens(result(line(polygon=polygon)), page)
    assert error.value.code == "INVALID_OCR_OUTPUT"


def test_rotated_rescaled_polygon_maps_exactly_to_source():
    page = PreparedImage(b"", 100, 50, 25, 50, {"rotation": 90})
    polygon = ((2.5, 5.0), (10.0, 6.5), (9.0, 20.5), (3.0, 19.0))
    (token,) = source_tokens(result(line(polygon=polygon)), page)
    assert token.box == (10.0, 30.0, 41.0, 45.0)


def test_empty_result_and_whitespace_are_distinct():
    page = PreparedImage(b"", 10, 10, 10, 10, {"rotation": 0})
    assert source_tokens(result(), page) == ()
    with pytest.raises(PipelineError, match="dòng chữ rỗng"):
        source_tokens(result(line(text="  ")), page)


def test_line_tokens_extract_five_local_fields_without_word_boxes():
    page = PreparedImage(b"", 10, 10, 10, 10, {"rotation": 0})
    tokens = source_tokens(
        result(
            line("Số hóa đơn: 0012", score=None),
            line("Ngày hóa đơn: 12/12/2026"),
            line("Đơn vị bán hàng: Công ty Mẫu"),
            line("Tổng thanh toán: 1.250.000 VND"),
        ),
        page,
    )
    fields = {field.field_id: field for field in extract(tokens, "hoa_don", minimum_ocr_score=0.5)}
    assert {key: field.normalized_value for key, field in fields.items()} == {
        "invoice_number": "0012",
        "invoice_date": "2026-12-12",
        "seller_name": "Công ty Mẫu",
        "total_amount": 1250000,
        "currency": "VND",
    }
    assert fields["invoice_number"].ocr_score is None
    assert (
        fields["total_amount"].evidence_token_ids
        == fields["currency"].evidence_token_ids
        == ("paddle-line-4",)
    )
    assert all(
        set(field.evidence_token_ids) <= {token.token_id for token in tokens}
        for field in fields.values()
    )


def test_low_line_score_keeps_evidence_but_abstains():
    page = PreparedImage(b"", 10, 10, 10, 10, {"rotation": 0})
    tokens = source_tokens(result(line("Số hóa đơn: 0012", score=0.2)), page)
    fields = {field.field_id: field for field in extract(tokens, "hoa_don", minimum_ocr_score=0.5)}
    prediction = fields["invoice_number"]
    assert prediction.normalized_value is None
    assert prediction.evidence_token_ids == ("paddle-line-1",)
    assert prediction.ocr_score == 0.2


def test_recognition_metadata_identifies_actual_line_granularity(monkeypatch):
    page = PreparedImage(b"", 10, 10, 10, 10, {"rotation": 0})
    runtime = object()

    def mock_raw(image, selected, timeout):
        assert (image, selected, timeout) == (page, runtime, 15)
        return result(line()), {"engine": "paddleocr", "model_revision": "locked"}

    monkeypatch.setattr(paddle_evidence, "recognize_raw", mock_raw)
    tokens, metadata = paddle_evidence.recognize_paddle(page, runtime, 15)
    assert len(tokens) == 1
    assert metadata == {
        "engine": "paddleocr",
        "model_revision": "locked",
        "evidence_granularity": "line",
    }
