"""Render an editable Word report from an accepted export snapshot."""

import re
from collections.abc import Iterable, Iterator
from heapq import merge
from io import BytesIO

import regex
from docx import Document
from docx.document import Document as WordDocument
from docx.enum.section import WD_ORIENT
from docx.enum.style import WD_STYLE_TYPE
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Mm, Pt, RGBColor
from docx.text.paragraph import Paragraph

from docintel.domain.documents import DEFINITIONS, ProductExportArtifact
from docintel.domain.invoice import HEAD, Item
from docintel.exporting.text import encode_text

_TITLES = {"hoa_don": "Báo cáo hóa đơn", "don_de_nghi": "Báo cáo đơn đề nghị"}
DOCX_MEDIA_TYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
_FONT = "Noto Sans"
_SOFT_BREAK_STYLE = "Export Soft Break"
# Give wide glyphs room inside the 120 mm value column, including cell padding.
_WORD_CHUNK_LENGTH = 24
_ROW_FRAGMENT_LENGTH = 480
_LONG_WORD = re.compile(rf"\S{{{_WORD_CHUNK_LENGTH + 1},}}")
_SPACE = re.compile(r"\s+")
_TEXT_UNIT = regex.compile(r"\\\\|\\u[0-9A-F]{4}|\X")
INVOICE_HEADERS = (
    ("invoice_time", "Giờ (HH:mm)"),
    ("seller_address", "Địa chỉ bên bán"),
    ("seller_tax_id", "MST bên bán"),
    ("seller_phone", "Số điện thoại"),
    ("buyer_name", "Tên bên mua"),
    ("buyer_address", "Địa chỉ bên mua"),
    ("buyer_tax_id", "MST bên mua"),
    ("subtotal", "Tổng tiền hàng"),
    ("discount_amount", "Giảm giá toàn đơn"),
    ("tax_rate", "Thuế suất (%)"),
    ("tax_amount", "Tiền thuế"),
    ("tax_included", "Giá đã gồm thuế"),
    ("service_fee", "Phí dịch vụ"),
    ("payment_method", "Thanh toán bằng"),
    ("cash_received", "Tiền khách đưa"),
    ("change_amount", "Tiền thừa"),
)
ITEM_FIELDS = (
    ("line_no", "STT"),
    ("product_code", "Mã hàng"),
    ("product_name", "Tên hàng"),
    ("unit", "Đơn vị"),
    ("quantity", "Số lượng"),
    ("unit_price", "Đơn giá"),
    ("discount_amount", "Giảm giá"),
    ("line_amount", "Thành tiền"),
)


def _optional_rows(mapping, data):
    for key, label in mapping:
        value = data[key]
        if value is None:
            yield f"{label} (chưa có giá trị)", ""
        elif value == "":
            yield f"{label} (chuỗi rỗng)", ""
        else:
            if type(value) not in (str, int):
                raise ValueError("An export value must be exact text or an integer")
            yield label, value


def _check_mapping(artifact: ProductExportArtifact, data: dict) -> None:
    keys = {field.field_id for field in DEFINITIONS[artifact.document_type]}
    if artifact.schema_version == "2.0.0":
        if tuple(key for key, _ in INVOICE_HEADERS) != HEAD or tuple(
            key for key, _ in ITEM_FIELDS
        ) != tuple(Item.model_fields):
            raise ValueError("DOCX invoice mapping does not match the domain schema")
        keys.update(key for key, _ in INVOICE_HEADERS)
        keys.add("items")
        if any(set(item) != set(Item.model_fields) for item in data["items"]):
            raise ValueError("DOCX item contains unmapped fields")
    if set(data) != keys:
        raise ValueError("DOCX data contains unmapped fields")


def _configure_page(document: WordDocument) -> None:
    section = document.sections[0]
    section.orientation = WD_ORIENT.PORTRAIT
    section.page_width = Mm(210)
    section.page_height = Mm(297)
    section.top_margin = section.bottom_margin = Mm(20)
    section.left_margin = section.right_margin = Mm(20)
    document.styles.add_style(_SOFT_BREAK_STYLE, WD_STYLE_TYPE.CHARACTER)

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


def _soft_break_offsets(text: str) -> Iterator[int]:
    for word in _LONG_WORD.finditer(text):
        start = word.start()
        for unit in _TEXT_UNIT.finditer(text, word.start(), word.end()):
            if unit.end() - start > _WORD_CHUNK_LENGTH and unit.start() > start:
                yield unit.start()
                start = unit.start()


def _value_fragments(text: str) -> Iterator[str]:
    if len(text) <= _ROW_FRAGMENT_LENGTH:
        yield text
        return

    boundaries = merge((space.end() for space in _SPACE.finditer(text)), _soft_break_offsets(text))
    start = previous = 0
    for boundary in boundaries:
        if boundary - start > _ROW_FRAGMENT_LENGTH:
            split = previous if previous > start else boundary
            yield text[start:split]
            start = split
        previous = boundary
    if start < len(text):
        if len(text) - start > _ROW_FRAGMENT_LENGTH and previous > start:
            yield text[start:previous]
            start = previous
        if start < len(text):
            yield text[start:]


def _write_text(paragraph: Paragraph, encoded: str, *, bold: bool) -> None:
    start = 0
    for offset in _soft_break_offsets(encoded):
        paragraph.add_run(encoded[start:offset]).bold = bold
        # A dedicated style distinguishes inserted breaks from a source U+200B.
        paragraph.add_run("\u200b", style=_SOFT_BREAK_STYLE)
        start = offset
    paragraph.add_run(encoded[start:]).bold = bold


def _table_rows(
    header: tuple[str, str], rows: Iterable[tuple[str, str | int]]
) -> Iterator[tuple[str, str, bool]]:
    yield encode_text(header[0]), encode_text(header[1]), False
    for label, value in rows:
        if value is None:
            raise ValueError("A required confirmed export field is null")
        fragments = list(_value_fragments(encode_text(str(value))))
        # Each continuation is short enough to keep its own label on the same page.
        for index, fragment in enumerate(fragments):
            caption = f"{label} (tiếp)" if index else label
            yield encode_text(caption), fragment, len(fragments) > 1


def _add_table(
    document: WordDocument,
    header: tuple[str, str],
    rows: Iterable[tuple[str, str | int]],
    *,
    keep_rows: bool = False,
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

    for index, (label, text, continuation) in enumerate(_table_rows(header, rows)):
        row = table.add_row()
        if index == 0:
            row._tr.get_or_add_trPr().append(OxmlElement("w:tblHeader"))
        if continuation or keep_rows:
            row._tr.get_or_add_trPr().append(OxmlElement("w:cantSplit"))
        for cell, width, value in zip(row.cells, widths, (label, text), strict=True):
            cell.width = width
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.TOP
            paragraph = cell.paragraphs[0]
            paragraph.paragraph_format.space_after = Pt(4)
            paragraph.paragraph_format.keep_with_next = index == 0
            _write_text(paragraph, value, bold=index == 0)


def render_docx(artifact: ProductExportArtifact) -> bytes:
    """Create a complete DOCX package without opening a file or reading external data."""
    data = artifact.data.model_dump()
    _check_mapping(artifact, data)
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

    if artifact.schema_version == "2.0.0":
        document.add_paragraph(
            "Quy ước: nhãn (chưa có giá trị) là null; nhãn (chuỗi rỗng) là văn bản rỗng. "
            "Giá trị 0 và văn bản null được giữ nguyên. "
            "Số và mã được trình bày bằng văn bản chính xác."
        )
    fields = [(field.label, data[field.field_id]) for field in DEFINITIONS[artifact.document_type]]
    if artifact.schema_version == "2.0.0":
        fields.extend(_optional_rows(INVOICE_HEADERS, data))
    _add_table(
        document,
        ("Trường", "Giá trị"),
        fields,
        keep_rows=artifact.schema_version == "2.0.0",
    )
    if artifact.schema_version == "2.0.0":
        document.add_heading("Hàng hóa", level=1)
        if not data["items"]:
            document.add_paragraph("Không có dòng hàng trong dữ liệu đã xác nhận.")
        for position, item in enumerate(data["items"], start=1):
            document.add_heading(f"Dòng hàng {position} · STT {item['line_no']}", level=1)
            _add_table(
                document,
                (f"Dòng {position} · STT {item['line_no']}", "Giá trị"),
                _optional_rows(ITEM_FIELDS, item),
                keep_rows=True,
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
        keep_rows=artifact.schema_version == "2.0.0",
    )

    with BytesIO() as output:
        document.save(output)
        return output.getvalue()
