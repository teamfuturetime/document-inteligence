"""Pixel budget boundaries and complete text bounds before raster allocation."""

import pytest
from PIL import Image

from docintel.exporting.png_fonts import load_fonts
from docintel.exporting.png_layout import (
    Paragraph,
    PngLimitError,
    layout_report,
    validate_dimensions,
)
from docintel.exporting.text import encode_text


@pytest.mark.parametrize("height", [9999, 10000])
def test_exact_pixel_boundaries_are_valid_without_allocating_image(monkeypatch, height):
    monkeypatch.setattr(Image, "new", lambda *a, **k: pytest.fail("Unexpected image allocation"))
    validate_dimensions(1600, height)


def test_overflow_dimension_is_rejected_without_an_oversized_raster(monkeypatch):
    monkeypatch.setattr(Image, "new", lambda *a, **k: pytest.fail("Unexpected image allocation"))
    with pytest.raises(PngLimitError):
        validate_dimensions(1600, 10001)


def test_layout_bounds_account_for_bearings_whitespace_encoding_and_metadata():
    fonts = load_fonts()
    source = "Nguyễn Ánh & <Mẫu> e\u0301 \\u0000\n" * 30
    layout = layout_report(
        [
            Paragraph("Báo cáo hóa đơn", "title", 24),
            Paragraph(source, "value", 24),
            Paragraph("ID 0000 · r3", "metadata"),
        ],
        fonts,
    )
    assert layout.width == 1600 and layout.height <= 10000
    assert "".join(line.text for line in layout.lines if line.role == "value") == encode_text(
        source
    )
    for line in layout.lines:
        left, top, right, bottom = line.bounds
        assert 64 <= left <= right <= 1536
        assert 64 <= top <= bottom <= layout.height - 64


def test_huge_text_stops_before_later_groups_or_image_allocation(monkeypatch):
    def content():
        yield Paragraph("W" * 16000, "value")
        pytest.fail("Overflow must stop measuring later groups")

    monkeypatch.setattr(Image, "new", lambda *a, **k: pytest.fail("Unexpected image allocation"))
    with pytest.raises(PngLimitError):
        layout_report(content(), load_fonts())
