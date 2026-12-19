"""Measure the exact encoded text with the face that will draw it."""

import math
from collections.abc import Iterator
from dataclasses import dataclass

import regex

from docintel.exporting.png_fonts import FontFace

_PART = regex.compile(r"\S+\s*|\s+")
_UNIT = regex.compile(r"\\\\|\\u[0-9A-F]{4}|\X")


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


def _fit_end(text: str, ends: list[int], start: int, prefix: str, face: FontFace, width: int):
    """Bound each measurement by exponential search, even for very long tokens."""
    offset = ends[start - 1] if start else 0
    low, step = start, 1
    while low < len(ends):
        high = min(len(ends), start + step)
        if measure_text(prefix + text[offset : ends[high - 1]], face).width > width:
            break
        low = high
        step *= 2
    else:
        return low
    while low + 1 < high:
        middle = (low + high) // 2
        if measure_text(prefix + text[offset : ends[middle - 1]], face).width <= width:
            low = middle
        else:
            high = middle
    return low


def wrap_text(text: str, face: FontFace, width: int = 1472) -> Iterator[str]:
    """Preserve encoded text exactly; prefer word boundaries, never split a unit."""
    if width < 1:
        raise ValueError("PNG text width must be positive")
    face.check(text)
    line = ""
    for part in _PART.finditer(text):
        value = part.group()
        ends = [unit.end() for unit in _UNIT.finditer(value)]
        if _fit_end(value, ends, 0, line, face, width) == len(ends):
            line += value
            continue
        if line:
            yield line
            line = ""
        start = 0
        while start < len(ends):
            end = _fit_end(value, ends, start, "", face, width)
            if end == start:
                raise ValueError("A PNG text unit cannot fit the fixed content width")
            fragment = value[(ends[start - 1] if start else 0) : ends[end - 1]]
            if end == len(ends):
                line = fragment
            else:
                yield fragment
            start = end
    yield line
