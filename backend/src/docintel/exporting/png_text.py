"""Measure the exact encoded text with the face that will draw it."""

import math
from dataclasses import dataclass

from docintel.exporting.png_fonts import FontFace


@dataclass(frozen=True)
class TextMetrics:
    bounds: tuple[int, int, int, int]
    width: int
    line_height: int


def measure_text(text: str, face: FontFace) -> TextMetrics:
    """Include both ink bearings and advance; blank values still consume a line."""
    face.check(text)
    left, top, right, bottom = face.font.getbbox(text, anchor="lt")
    ascent, descent = face.font.getmetrics()
    return TextMetrics(
        (left, top, right, bottom),
        math.ceil(max(right - left, face.font.getlength(text))),
        math.ceil(max(face.size * 1.25, ascent + descent, bottom - top)),
    )
