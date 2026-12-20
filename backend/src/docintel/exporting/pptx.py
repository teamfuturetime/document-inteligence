"""Serialize measured report pages into editable PowerPoint text and tables."""

from io import BytesIO

from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.text import MSO_AUTO_SIZE, MSO_VERTICAL_ANCHOR, PP_ALIGN
from pptx.oxml.xmlchemy import OxmlElement
from pptx.util import Pt

from docintel.domain.documents import ProductExportArtifact
from docintel.exporting.pptx_layout import (
    BODY_TOP,
    CELL_X,
    CELL_Y,
    LABEL_WIDTH,
    LEFT,
    WIDTH,
    plan_report,
    report_fonts,
)

PPTX_MEDIA_TYPE = "application/vnd.openxmlformats-officedocument.presentationml.presentation"
FONT_NAME = "Noto Sans"


def _text(frame, lines, size, line_height, *, bold=False, align=PP_ALIGN.LEFT):
    frame.clear()
    frame.auto_size = MSO_AUTO_SIZE.NONE
    frame.word_wrap = False
    frame.vertical_anchor = MSO_VERTICAL_ANCHOR.TOP
    paragraph = frame.paragraphs[0]
    paragraph.alignment = align
    paragraph.line_spacing = Pt(line_height)
    paragraph.space_before = paragraph.space_after = Pt(0)
    for index, line in enumerate(lines):
        if index:
            paragraph.add_line_break()
        run = paragraph.add_run()
        run.text = line
        run.font.name = FONT_NAME
        run.font.size = Pt(size)
        run.font.bold = bold
        run.font.color.rgb = RGBColor(0, 0, 0)
        for name in ("a:ea", "a:cs"):
            font = OxmlElement(name)
            font.set("typeface", FONT_NAME)
            run._r.get_or_add_rPr().append(font)


def _box(slide, name, x, y, width, height, lines, size, line_height, **style):
    shape = slide.shapes.add_textbox(Pt(x), Pt(y), Pt(width), Pt(height))
    shape.name = name
    frame = shape.text_frame
    frame.margin_left = frame.margin_right = Pt(0)
    frame.margin_top = frame.margin_bottom = Pt(0)
    _text(frame, lines, size, line_height, **style)


def render_pptx(artifact: ProductExportArtifact) -> bytes:
    fonts = report_fonts()
    plan = plan_report(artifact, fonts)
    presentation = Presentation()
    presentation.slide_width, presentation.slide_height = 12192000, 6858000
    presentation.core_properties.title = plan.title
    presentation.core_properties.author = ""
    presentation.core_properties.last_modified_by = ""
    for index, page in enumerate(plan.pages, 1):
        slide = presentation.slides.add_slide(presentation.slide_layouts[6])
        slide.background.fill.solid()
        slide.background.fill.fore_color.rgb = RGBColor(255, 255, 255)
        _box(
            slide,
            "report-title",
            LEFT,
            36,
            WIDTH,
            44,
            (plan.title,),
            28,
            plan.line_heights["title"],
            bold=True,
        )
        _box(
            slide,
            f"section:{page.section}",
            LEFT,
            88,
            WIDTH,
            32,
            (page.heading,),
            20,
            plan.line_heights["label"],
            bold=True,
        )
        line_height = plan.line_heights["metadata" if page.metadata else "value"]
        size = 14 if page.metadata else 20
        if page.rows:
            shape = slide.shapes.add_table(
                len(page.rows),
                2,
                Pt(LEFT),
                Pt(BODY_TOP),
                Pt(WIDTH),
                Pt(sum(row.height for row in page.rows)),
            )
            shape.name = "report-fields"
            table = shape.table
            table.first_row = table.first_col = table.horz_banding = table.vert_banding = False
            table.columns[0].width = Pt(LABEL_WIDTH)
            table.columns[1].width = Pt(WIDTH - LABEL_WIDTH)
            for row, content in zip(table.rows, page.rows, strict=True):
                row.height = Pt(content.height)
                for col, lines in enumerate((content.label, content.value)):
                    cell = row.cells[col]
                    cell.vertical_anchor = MSO_VERTICAL_ANCHOR.TOP
                    cell.margin_left = cell.margin_right = Pt(CELL_X)
                    cell.margin_top = cell.margin_bottom = Pt(CELL_Y)
                    cell.fill.solid()
                    cell.fill.fore_color.rgb = (
                        RGBColor(245, 247, 250) if col == 0 else RGBColor(255, 255, 255)
                    )
                    _text(cell.text_frame, lines, size, line_height, bold=col == 0)
        elif page.notice:
            _box(
                slide,
                "empty-items",
                LEFT,
                BODY_TOP,
                WIDTH,
                plan.body_height,
                page.notice,
                size,
                line_height,
            )
        _box(
            slide,
            "report-footer",
            LEFT,
            plan.footer_top,
            WIDTH - 116,
            len(plan.footer) * plan.line_heights["metadata"],
            plan.footer,
            14,
            plan.line_heights["metadata"],
        )
        _box(
            slide,
            "slide-number",
            LEFT + WIDTH - 100,
            plan.footer_top,
            100,
            plan.line_heights["metadata"],
            (f"{index}/{len(plan.pages)}",),
            14,
            plan.line_heights["metadata"],
            align=PP_ALIGN.RIGHT,
        )
    with BytesIO() as output:
        presentation.save(output)
        return output.getvalue()
