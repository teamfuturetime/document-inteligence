"""Render a complete fixed-width PNG from a detached accepted export snapshot."""

from contextlib import closing
from io import BytesIO

from PIL import Image, ImageDraw

from docintel.domain.documents import ProductExportArtifact
from docintel.exporting.png_content import report_content
from docintel.exporting.png_fonts import load_fonts
from docintel.exporting.png_layout import layout_report, validate_dimensions

PNG_MEDIA_TYPE = "image/png"


def render_png(artifact: ProductExportArtifact) -> bytes:
    fonts = load_fonts()
    layout = layout_report(report_content(artifact), fonts)
    validate_dimensions(layout.width, layout.height)
    with closing(Image.new("RGB", (layout.width, layout.height), "white")) as image:
        drawing = ImageDraw.Draw(image)
        for line in layout.lines:
            drawing.text(
                (line.x, line.y),
                line.text,
                font=fonts[line.role].font,
                fill="black",
                anchor="lt",
            )
        with BytesIO() as output:
            image.save(output, format="PNG")
            return output.getvalue()
