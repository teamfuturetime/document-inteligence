"""Measure/render agreement uses real pinned font metrics, not character counts."""

import pytest

from docintel.exporting.png_fonts import load_fonts
from docintel.exporting.png_text import measure_text


@pytest.fixture(scope="module")
def faces():
    return load_fonts()


@pytest.mark.parametrize("role", ["title", "label", "value", "metadata"])
@pytest.mark.parametrize(
    "text", ["Tiếng Việt Nguyễn Ánh", "e\u0301", "jÁ", "0001.25000000", "", "   "]
)
def test_metrics_include_ink_advance_and_full_line_height(faces, role, text):
    face = faces[role]
    metrics = measure_text(text, face)
    left, top, right, bottom = face.font.getbbox(text, anchor="lt")
    assert metrics.bounds == (left, top, right, bottom)
    assert metrics.width >= max(right - left, face.font.getlength(text))
    assert metrics.line_height >= max(face.size * 1.25, sum(face.font.getmetrics()), bottom - top)


def test_actual_glyph_width_and_bold_metrics_are_used(faces):
    assert (
        measure_text("W" * 20, faces["value"]).width > measure_text("i" * 20, faces["value"]).width
    )
    assert (
        measure_text("Invoice", faces["label"]).width
        != measure_text("Invoice", faces["value"]).width
    )
