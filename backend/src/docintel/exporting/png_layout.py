"""Plan all PNG text and reject oversized output before allocating any raster."""

from collections.abc import Iterable
from dataclasses import dataclass

from docintel.exporting.png_fonts import FontFace
from docintel.exporting.png_text import measure_text, wrap_text
from docintel.exporting.text import encode_text

WIDTH = 1600
PADDING = 64
MAX_HEIGHT = 10000
MAX_PIXELS = 16000000


class PngLimitError(ValueError):
    """The complete report cannot fit within the specified pixel budget."""


@dataclass(frozen=True)
class Paragraph:
    text: str
    role: str
    gap_after: int = 0


@dataclass(frozen=True)
class Line:
    text: str
    role: str
    x: int
    y: int
    bounds: tuple[int, int, int, int]


@dataclass(frozen=True)
class Layout:
    lines: tuple[Line, ...]
    height: int
    width: int = WIDTH


def validate_dimensions(width: int, height: int) -> None:
    if width != WIDTH or height < 1:
        raise ValueError("Invalid PNG report dimensions")
    if height > MAX_HEIGHT or width * height > MAX_PIXELS:
        raise PngLimitError("PNG report exceeds the pixel budget")


def layout_report(paragraphs: Iterable[Paragraph], fonts: dict[str, FontFace]) -> Layout:
    """Encoding, measuring and dimension checks finish before any Image exists."""
    cursor = PADDING
    lines = []
    for paragraph in paragraphs:
        if paragraph.gap_after < 0:
            raise ValueError("PNG paragraph gap cannot be negative")
        face = fonts[paragraph.role]
        for text in wrap_text(encode_text(paragraph.text), face, WIDTH - 2 * PADDING):
            metrics = measure_text(text, face)
            validate_dimensions(WIDTH, cursor + metrics.line_height + PADDING)
            left, top, right, bottom = metrics.bounds
            x, y = PADDING - left, cursor - top
            bounds = x + left, y + top, x + right, y + bottom
            if not (PADDING <= bounds[0] <= bounds[2] <= WIDTH - PADDING):
                raise ValueError("PNG text ink exceeds the content width")
            lines.append(Line(text, paragraph.role, x, y, bounds))
            cursor += metrics.line_height
        cursor += paragraph.gap_after
        validate_dimensions(WIDTH, cursor + PADDING)
    return Layout(tuple(lines), cursor + PADDING)
