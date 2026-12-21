"""Map Paddle line polygons to the existing source-pixel evidence model."""

from document_pipeline.errors import PipelineError
from document_pipeline.models import Token
from document_pipeline.paddle import PaddleResult, PaddleRuntime, recognize_raw
from document_pipeline.preprocessing import PreparedImage


def _source_bounds(polygon, page: PreparedImage) -> tuple[float, float, float, float]:
    if any(
        not (0 <= x <= page.processed_width and 0 <= y <= page.processed_height) for x, y in polygon
    ):
        raise PipelineError("INVALID_OCR_OUTPUT", "PaddleOCR trả vùng ngoài ảnh xử lý.")
    # Each oriented corner must form a consistent, nondegenerate convex quad.
    turns = []
    for index, (x, y) in enumerate(polygon):
        bx, by = polygon[(index + 1) % 4]
        cx, cy = polygon[(index + 2) % 4]
        turns.append((bx - x) * (cy - by) - (by - y) * (cx - bx))
    if not (all(turn > 0 for turn in turns) or all(turn < 0 for turn in turns)):
        raise PipelineError("INVALID_OCR_OUTPUT", "PaddleOCR trả polygon không hợp lệ.")
    return page.source_polygon_box(polygon)


def source_tokens(result: PaddleResult, page: PreparedImage) -> tuple[Token, ...]:
    """Keep engine line order, with one evidence span per actual recognized line."""
    tokens = []
    for index, line in enumerate(result.lines, start=1):
        if not line.text.strip():
            raise PipelineError("INVALID_OCR_OUTPUT", "PaddleOCR trả dòng chữ rỗng.")
        bounds = _source_bounds(line.polygon, page)
        line_id = f"paddle-line-{index}"
        tokens.append(
            Token(
                token_id=line_id,
                line_id=line_id,
                text=line.text,
                box=bounds,
                confidence=line.confidence,
            )
        )
    return tuple(tokens)


def recognize_paddle(page: PreparedImage, runtime: PaddleRuntime, timeout: float):
    result, metadata = recognize_raw(page, runtime, timeout)
    return source_tokens(result, page), {**metadata, "evidence_granularity": "line"}
