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


def test_paddle_failure_propagates_without_fallback(monkeypatch, tmp_path):
    from document_pipeline.errors import PipelineError

    page = PreparedImage(b"", 20, 20, 10, 10, {"rotation": 0})

    def fail(*_):
        raise PipelineError("OCR_UNAVAILABLE", "test runtime failure")

    monkeypatch.setattr(service, "prepare_image", lambda *_: page)
    monkeypatch.setattr(service, "runtime_metadata", lambda: {})
    monkeypatch.setattr(service, "recognize_paddle", fail)
    monkeypatch.setattr(service, "recognize", lambda *_: pytest.fail("Unexpected fallback"))
    with pytest.raises(PipelineError, match="test runtime failure"):
        service.DocumentPipeline(tmp_path, paddle_runtime=object()).run(b"input", "hoa_don")


def test_paddle_rejects_application_before_preprocessing(monkeypatch, tmp_path):
    from document_pipeline.errors import PipelineError

    monkeypatch.setattr(
        service, "prepare_image", lambda *_: pytest.fail("Unexpected preprocessing")
    )
    with pytest.raises(PipelineError) as error:
        service.DocumentPipeline(tmp_path, paddle_runtime=object()).run(b"input", "don_de_nghi")
    assert error.value.code == "UNSUPPORTED_SCHEMA"


def test_default_pipeline_keeps_tesseract_for_application(monkeypatch, tmp_path):
    page = PreparedImage(b"", 20, 20, 10, 10, {"rotation": 0})
    monkeypatch.setattr(service, "prepare_image", lambda *_: page)
    monkeypatch.setattr(service, "runtime_metadata", lambda: {})
    monkeypatch.setattr(
        service, "recognize_paddle", lambda *_: pytest.fail("Unexpected Paddle call")
    )
    monkeypatch.setattr(service, "recognize", lambda *_: ((), {"engine": "tesseract"}))
    result = service.DocumentPipeline(tmp_path).run(b"input", "don_de_nghi")
    assert result.metadata["engine"] == "tesseract"
    assert result.warnings == ("NO_TEXT_DETECTED",)
