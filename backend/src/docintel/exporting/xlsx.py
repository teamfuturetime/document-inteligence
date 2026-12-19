"""Build an XLSX workbook from an already accepted export snapshot."""

import re
from io import BytesIO
from zipfile import ZIP_DEFLATED, ZipFile

from openpyxl import Workbook
from openpyxl.cell.rich_text import CellRichText
from openpyxl.comments import Comment
from openpyxl.styles import Alignment, Font
from openpyxl.utils import get_column_letter
from openpyxl.worksheet._writer import WorksheetWriter
from openpyxl.writer.excel import ExcelWriter

from docintel.domain.documents import (
    DEFINITIONS,
    DetailedInvoice,
    FinalInvoiceData,
    ProductExportArtifact,
)
from docintel.domain.invoice import MONEY
from docintel.exporting.text import encode_text

XLSX_MEDIA_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
CELL_LIMIT = 32_767
MAX_EXACT_AMOUNT = 999_999_999_999_999
PRECISION_WARNING = (
    "Excel có thể làm tròn số tiền; dùng data.total_amount_exact hoặc JSON để lấy giá trị đầy đủ."
)
_XSTRING_BOUNDARY = re.compile(r"(?<=_)(?=x[0-9a-fA-F]{4}_)")
_ALIGNMENT = Alignment(wrap_text=True, vertical="top")
_HEADER_FONT = Font(bold=True)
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
ITEM_COLUMNS = (
    ("line_no", "STT"),
    ("product_code", "Mã hàng"),
    ("product_name", "Tên hàng"),
    ("unit", "Đơn vị"),
    ("quantity", "Số lượng"),
    ("unit_price", "Đơn giá"),
    ("discount_amount", "Giảm giá"),
    ("line_amount", "Thành tiền"),
)


class XlsxCellLimitError(ValueError):
    """Encoded text cannot fit in an XLSX cell without data loss."""


class _BufferedExcelWriter(ExcelWriter):
    """Keep worksheet XML in request memory, including on serialization failure."""

    def write_worksheet(self, sheet):
        # openpyxl 3.1.5 normally stages XML on disk and unlinks it after adding
        # the sheet to the ZIP. These worksheets only have cells and comments.
        with BytesIO() as xml:
            writer = WorksheetWriter(sheet, out=xml)
            try:
                writer.write()
            finally:
                writer.close()
            sheet._rels = writer._rels
            self._archive.writestr(sheet.path[1:], xml.getbuffer())
        self.manifest.append(sheet)


def write_cell(sheet, row: int, column: int, value: str | int | None):
    cell = sheet.cell(row, column)
    if isinstance(value, str):
        encoded = encode_text(value)
        if len(encoded.encode("utf-16-le")) // 2 > CELL_LIMIT:
            raise XlsxCellLimitError("Export text exceeds the XLSX cell limit")
        # Keep literal _xHHHH_ text across independent OOXML <t> runs so Excel
        # cannot decode it as an ST_Xstring escape. The runs have no style overrides.
        parts = _XSTRING_BOUNDARY.split(encoded)
        cell.value = CellRichText(parts) if len(parts) > 1 else encoded
        cell.data_type = "s"
        cell.number_format = "@"
    elif value is None:
        cell.value = None
        cell.number_format = "@"
    elif type(value) is int:
        cell.value = value
        cell.number_format = "0"
    else:
        raise ValueError("Export cell requires a text or integer value")
    cell.alignment = _ALIGNMENT
    if row == 1:
        cell.font = _HEADER_FONT
    return cell


def write_invoice_cell(sheet, row, column, value, path, key, metadata):
    cell = write_cell(sheet, row, column, value)
    if value is None:
        metadata.append(("xlsx.null." + path, "true"))
    elif value == "":
        metadata.append(("xlsx.empty_text." + path, "true"))
    elif key in MONEY:
        exact = value <= MAX_EXACT_AMOUNT
        if path != "data.total_amount":  # Keep the existing v1 metadata key only once.
            metadata.append((path + "_exact", str(value)))
        metadata.append(("xlsx.precision." + path, "exact_numeric" if exact else "use_exact_text"))
        if not exact:
            warning = (
                f"Excel có thể làm tròn số tiền; dùng {path}_exact hoặc JSON để lấy giá trị đầy đủ."
            )
            cell.comment = Comment(encode_text(warning), "DocIntel")
    return cell


def render_xlsx(artifact: ProductExportArtifact) -> bytes:
    workbook = Workbook()
    data = workbook.active
    data.title = "Du lieu"
    data.freeze_panes = "A2"
    info = workbook.create_sheet("Thong tin")
    info.column_dimensions["A"].width = 36
    info.column_dimensions["B"].width = 64
    write_cell(info, 1, 1, "Khóa")
    write_cell(info, 1, 2, "Giá trị")

    metadata = [
        ("document_type", artifact.document_type),
        ("schema_version", artifact.schema_version),
        ("document_id", artifact.document_id),
        ("run_id", artifact.run_id),
        ("revision", artifact.revision),
        ("review_status", artifact.review_status),
        ("exported_at", artifact.exported_at.isoformat()),
        ("provenance.data_origin", artifact.provenance.data_origin),
        ("provenance.prediction_source", artifact.provenance.prediction_source),
    ]
    values = artifact.data.model_dump()
    if isinstance(artifact.data, FinalInvoiceData):
        amount = artifact.data.total_amount
        exact = amount <= MAX_EXACT_AMOUNT
        metadata.extend(
            [
                ("data.total_amount_exact", str(amount)),
                ("xlsx.amount_precision", "exact_numeric" if exact else "use_exact_text"),
            ]
        )
        if not exact:
            metadata.append(("xlsx.amount_warning", PRECISION_WARNING))

    for column, field in enumerate(DEFINITIONS[artifact.document_type], start=1):
        write_cell(data, 1, column, field.label)
        if isinstance(artifact.data, DetailedInvoice):
            cell = write_invoice_cell(
                data,
                2,
                column,
                values[field.field_id],
                "data." + field.field_id,
                field.field_id,
                metadata,
            )
        else:
            cell = write_cell(data, 2, column, values[field.field_id])
        data.column_dimensions[get_column_letter(column)].width = (
            60 if field.field_id == "request_content" else 24
        )
        if field.field_id == "total_amount" and values[field.field_id] > MAX_EXACT_AMOUNT:
            cell.comment = Comment(encode_text(PRECISION_WARNING), "DocIntel")

    if isinstance(artifact.data, DetailedInvoice):
        expected = {field.field_id for field in DEFINITIONS["hoa_don"]}
        expected.update(key for key, _ in INVOICE_HEADERS)
        if set(values) != expected | {"items"}:
            raise ValueError("Unmapped invoice export fields")
        for column, (key, label) in enumerate(INVOICE_HEADERS, start=6):
            write_cell(data, 1, column, label)
            write_invoice_cell(data, 2, column, values[key], "data." + key, key, metadata)
            data.column_dimensions[get_column_letter(column)].width = 24
        items = workbook.create_sheet("Hang hoa")
        items.freeze_panes = "A2"
        for column, (_, label) in enumerate(ITEM_COLUMNS, start=1):
            write_cell(items, 1, column, label)
            items.column_dimensions[get_column_letter(column)].width = 24
        for row, item in enumerate(values["items"], start=2):
            if set(item) != {key for key, _ in ITEM_COLUMNS}:
                raise ValueError("Unmapped invoice item fields")
            for column, (key, _) in enumerate(ITEM_COLUMNS, start=1):
                path = f"data.items[{row - 2}].{key}"
                write_invoice_cell(items, row, column, item[key], path, key, metadata)

    for row, (key, value) in enumerate(metadata, start=2):
        write_cell(info, row, 1, key)
        write_cell(info, row, 2, value)

    with BytesIO() as output:
        with ZipFile(output, "w", ZIP_DEFLATED) as archive:
            _BufferedExcelWriter(workbook, archive).write_data()
        return output.getvalue()
