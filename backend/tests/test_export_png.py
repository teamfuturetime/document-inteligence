"""Raster decode checks image properties; plan/draw inputs check text fidelity."""

from io import BytesIO

import pytest
from PIL import Image, ImageChops, ImageDraw
from test_export_docx import snapshot
from test_export_xlsx_v2 import snapshot_v2

from docintel.exporting.png import render_png
from docintel.exporting.png_content import report_content
from docintel.exporting.png_fonts import PngFontError, load_fonts
from docintel.exporting.png_layout import PngLimitError, layout_report


@pytest.mark.parametrize("kind", ["hoa_don", "don_de_nghi", "invoice-v2", "invoice-v2-empty"])
def test_png_decode_dimensions_background_and_exact_draw_inputs(monkeypatch, kind):
    artifact = (
        snapshot_v2(items=[])
        if kind == "invoice-v2-empty"
        else snapshot_v2()
        if kind == "invoice-v2"
        else snapshot(kind)
    )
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


def test_vietnamese_combining_control_and_long_values_keep_all_ink_inside_canvas():
    source = "e\u0301 Nguyễn Ánh <XML> & \\literal\x00\n" * 20
    artifact = snapshot_v2(seller_address=source)
    plan = layout_report(report_content(artifact), load_fonts())
    with Image.open(BytesIO(render_png(artifact))) as image:
        with Image.new("RGB", image.size, "white") as white:
            with ImageChops.difference(image, white) as ink:
                left, top, right, bottom = ink.getbbox()
                assert 64 <= left < right <= 1536
                assert 64 <= top < bottom <= plan.height - 64
    # These compare exact draw-plan strings, not text inferred by OCR of the PNG.
    from docintel.exporting.text import encode_text

    text = "".join(line.text for line in plan.lines)
    assert encode_text(source) in text
    assert "Nguồn dự đoán" in text and artifact.provenance.prediction_source in text


def test_unsupported_glyph_fails_before_canvas_allocation(monkeypatch):
    def unexpected(*args, **kwargs):
        pytest.fail("Unsupported glyph reached canvas allocation")

    monkeypatch.setattr(Image, "new", unexpected)
    with pytest.raises(PngFontError, match="glyph unavailable"):
        render_png(snapshot_v2(seller_address="Mẫu 😀"))


@pytest.mark.parametrize("kind", ["long-value", "many-items"])
def test_real_content_overflow_fails_before_any_image_allocation(monkeypatch, kind):
    def unexpected(*args, **kwargs):
        pytest.fail("Overflow reached image allocation")

    monkeypatch.setattr(Image, "new", unexpected)
    if kind == "long-value":
        artifact = snapshot("don_de_nghi", request_content="W" * 16000)
    else:
        item = snapshot_v2().data.items[0].model_dump()
        artifact = snapshot_v2(items=[dict(item, line_no=i) for i in range(1, 41)])
    with pytest.raises(PngLimitError):
        render_png(artifact)


@pytest.mark.parametrize("fault", ["draw", "encode"])
def test_draw_or_encode_failure_closes_raster_and_partial_buffer(monkeypatch, fault):
    images = []
    streams = []
    create = Image.new

    def track(*args, **kwargs):
        image = create(*args, **kwargs)
        images.append(image)
        return image

    def fail_draw(*args, **kwargs):
        raise OSError("synthetic private draw fault")

    def fail_save(self, output, **kwargs):
        if fault == "draw":
            pytest.fail("A failed draw was encoded")
        assert kwargs["format"] == "PNG"
        streams.append(output)
        output.write(b"partial PNG")
        raise OSError("synthetic private encode fault")

    monkeypatch.setattr(Image, "new", track)
    monkeypatch.setattr(Image.Image, "save", fail_save)
    if fault == "draw":
        monkeypatch.setattr(ImageDraw.ImageDraw, "text", fail_draw)
    with pytest.raises(OSError, match="synthetic private"):
        render_png(snapshot())
    assert len(images) == 1
    with pytest.raises(ValueError, match="closed image"):
        images[0].getpixel((0, 0))
    assert all(stream.closed for stream in streams)
