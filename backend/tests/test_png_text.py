"""Measure/render agreement uses real pinned font metrics, not character counts."""

import pytest

from docintel.exporting.png_fonts import load_fonts
from docintel.exporting.png_text import measure_text, wrap_text
from docintel.exporting.text import encode_text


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


@pytest.mark.parametrize(
    "source",
    [
        "Nguyễn Ánh  & <Mẫu> " * 40,
        "W" * 16000,
        "e\u0301" * 400,
        "A\nB\x00" * 80,
        r"literal \u0000 \\" * 100,
        "",
        "   zero 0  ",
    ],
)
def test_wrapping_preserves_all_encoded_text_and_metrics(faces, source):
    text = encode_text(source)
    lines = list(wrap_text(text, faces["value"], 500))
    assert "".join(lines) == text
    assert all(measure_text(line, faces["value"]).width <= 500 for line in lines)
    assert all(not line.startswith("\u0301") for line in lines)


def test_long_tokens_have_bounded_measurement_probes(faces, monkeypatch):
    from docintel.exporting import png_text

    lengths = []
    original = png_text.measure_text

    def record(text, face):
        lengths.append(len(text))
        return original(text, face)

    monkeypatch.setattr(png_text, "measure_text", record)
    assert "".join(wrap_text("W" * 16000, faces["value"])) == "W" * 16000
    assert max(lengths) <= 128


def test_oversized_indivisible_grapheme_fails_instead_of_clipping(faces):
    with pytest.raises(ValueError, match="cannot fit"):
        list(wrap_text("W", faces["value"], 1))
