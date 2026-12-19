"""Raster decode checks image properties; plan/draw inputs check text fidelity."""

from io import BytesIO

import pytest
from PIL import Image, ImageDraw
from test_export_docx import snapshot
from test_export_xlsx_v2 import snapshot_v2

from docintel.exporting.png import render_png
from docintel.exporting.png_content import report_content
from docintel.exporting.png_fonts import load_fonts
from docintel.exporting.png_layout import layout_report


@pytest.mark.parametrize("kind", ["hoa_don", "don_de_nghi", "invoice-v2"])
def test_png_decode_dimensions_background_and_exact_draw_inputs(monkeypatch, kind):
    artifact = snapshot_v2() if kind == "invoice-v2" else snapshot(kind)
    before = artifact.model_dump_json()
    plan = layout_report(report_content(artifact), load_fonts())
    calls = []
    original = ImageDraw.ImageDraw.text

    def record(self, xy, text, *args, **kwargs):
        calls.append((xy, text, kwargs["anchor"]))
        return original(self, xy, text, *args, **kwargs)

    monkeypatch.setattr(ImageDraw.ImageDraw, "text", record)
    payload = render_png(artifact)
    assert payload.startswith(b"\x89PNG\r\n\x1a\n")
    with Image.open(BytesIO(payload)) as image:
        image.load()
        assert image.format == "PNG" and image.mode == "RGB"
        assert image.size == (1600, plan.height)
        assert image.width * image.height <= 16000000
        assert image.getpixel((0, 0)) == image.getpixel((1599, image.height - 1)) == (255, 255, 255)
        assert image.getextrema() == ((0, 255), (0, 255), (0, 255))
    assert calls == [((line.x, line.y), line.text, "lt") for line in plan.lines]
    assert artifact.model_dump_json() == before


def test_renderer_never_opens_a_source_image(monkeypatch):
    def unexpected(*args, **kwargs):
        pytest.fail("The PNG renderer attempted to open a source image")

    monkeypatch.setattr(Image, "open", unexpected)
    assert render_png(snapshot()).startswith(b"\x89PNG")
