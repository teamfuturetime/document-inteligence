"""Render an editable Word report from an accepted export snapshot."""

from collections.abc import Iterable
from io import BytesIO

from docx import Document
from docx.document import Document as WordDocument
from docx.enum.section import WD_ORIENT
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Mm, Pt, RGBColor

from docintel.domain.documents import DEFINITIONS, ProductExportArtifact
from docintel.exporting.text import encode_text

_TITLES = {"hoa_don": "Báo cáo hóa đơn", "don_de_nghi": "Báo cáo đơn đề nghị"}
_FONT = "Noto Sans"


def _configure_page(document: WordDocument) -> None:
    section = document.sections[0]
    section.orientation = WD_ORIENT.PORTRAIT
    section.page_width = Mm(210)
    section.page_height = Mm(297)
    section.top_margin = section.bottom_margin = Mm(20)
    section.left_margin = section.right_margin = Mm(20)

    for name, size, bold in (("Normal", 11, False), ("Title", 18, True), ("Heading 1", 13, True)):
        style = document.styles[name]
        style.font.name = _FONT
        style.font.size = Pt(size)
        style.font.bold = bold
        style.font.color.rgb = RGBColor(0, 0, 0)
        fonts = style.element.rPr.rFonts
        for attr in ("asciiTheme", "hAnsiTheme", "eastAsiaTheme", "cstheme"):
            fonts.attrib.pop(qn(f"w:{attr}"), None)
        fonts.set(qn("w:eastAsia"), _FONT)
        fonts.set(qn("w:cs"), _FONT)
        style.paragraph_format.keep_with_next = bold

    footer = section.footer.paragraphs[0]
    footer.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    footer.add_run(encode_text("Trang "))
    page_number = OxmlElement("w:fldSimple")
    page_number.set(qn("w:instr"), "PAGE")
    footer._p.append(page_number)


def _add_table(
    document: WordDocument, header: tuple[str, str], rows: Iterable[tuple[str, str | int]]
) -> None:
    table = document.add_table(rows=0, cols=2)
    table.style = "Table Grid"
    table.autofit = False
    widths = (Mm(50), Mm(120))
    for column, width in zip(table.columns, widths, strict=True):
        column.width = width
    table_width = table._tbl.tblPr.find(qn("w:tblW"))
    table_width.set(qn("w:type"), "dxa")
    table_width.set(qn("w:w"), str(Mm(170).twips))

    for index, pair in enumerate((header, *rows)):
        row = table.add_row()
        if index == 0:
            row._tr.get_or_add_trPr().append(OxmlElement("w:tblHeader"))
        for cell, width, value in zip(row.cells, widths, pair, strict=True):
            cell.width = width
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.TOP
            paragraph = cell.paragraphs[0]
            paragraph.paragraph_format.space_after = Pt(4)
            paragraph.paragraph_format.keep_with_next = index == 0
            if value is None:
                raise ValueError("A required confirmed export field is null")
            paragraph.add_run(encode_text(str(value))).bold = index == 0


def render_docx(artifact: ProductExportArtifact) -> bytes:
    """Create a complete DOCX package without opening a file or reading external data."""
    document = Document()
    _configure_page(document)
    title = _TITLES[artifact.document_type]
    document.core_properties.title = encode_text(title)
    document.add_paragraph(encode_text(title), style="Title")
    intro = (
        f"Loại tài liệu: {artifact.document_type} · "
        f"Nguồn dữ liệu: {artifact.provenance.data_origin}"
    )
    document.add_paragraph(encode_text(intro)).paragraph_format.keep_with_next = True

    data = artifact.data.model_dump()
    _add_table(
        document,
        ("Trường", "Giá trị"),
        ((field.label, data[field.field_id]) for field in DEFINITIONS[artifact.document_type]),
    )
    document.add_heading(encode_text("Thông tin xuất"), level=1)
    _add_table(
        document,
        ("Thông tin", "Giá trị"),
        (
            ("Loại tài liệu", artifact.document_type),
            ("Phiên bản dữ liệu", artifact.schema_version),
            ("Mã tài liệu", artifact.document_id),
            ("Mã lần xử lý", artifact.run_id),
            ("Bản sửa đổi", artifact.revision),
            ("Trạng thái review", artifact.review_status),
            ("Thời điểm xuất", artifact.exported_at.isoformat()),
            ("Nguồn dữ liệu", artifact.provenance.data_origin),
            ("Nguồn dự đoán", artifact.provenance.prediction_source),
        ),
    )

    with BytesIO() as output:
        document.save(output)
        return output.getvalue()
