import pytest

from document_pipeline import service
from document_pipeline.paddle import PaddleLine, PaddleResult
from document_pipeline.paddle_evidence import source_tokens
from document_pipeline.preprocessing import PreparedImage


def test_explicit_paddle_uses_shared_extraction_and_source_frame(monkeypatch, tmp_path):
    page = PreparedImage(b"", 20, 20, 10, 10, {"rotation": 0})
    runtime = object()
    raw = PaddleResult(
        lines=(
            PaddleLine(
                text="Số hóa đơn: 0012",
                polygon=((1.0, 2.0), (9.0, 2.0), (9.0, 5.0), (1.0, 5.0)),
                confidence=0.9,
            ),
        ),
        versions={},
    )

    def mock_paddle(prepared, selected, remaining):
        assert prepared is page
        assert selected is runtime
        assert 0 < remaining <= 60
        return source_tokens(raw, page), {"engine": "paddleocr", "evidence_granularity": "line"}

    monkeypatch.setattr(service, "prepare_image", lambda *_: page)
    monkeypatch.setattr(service, "runtime_metadata", lambda: {})
    monkeypatch.setattr(service, "recognize_paddle", mock_paddle)
    monkeypatch.setattr(service, "recognize", lambda *_: pytest.fail("Unexpected Tesseract call"))
    result = service.DocumentPipeline(tmp_path, paddle_runtime=runtime).run(b"input", "hoa_don")
    assert (result.image_width, result.image_height) == (20, 20)
    assert result.tokens[0].box == (2.0, 4.0, 18.0, 10.0)
    fields = {field.field_id: field for field in result.fields}
    assert fields["invoice_number"].normalized_value == "0012"
    assert fields["invoice_number"].evidence_token_ids == ("paddle-line-1",)
    assert result.metadata["evidence_granularity"] == "line"
    assert result.metadata["prediction_source"] == "model"
