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
