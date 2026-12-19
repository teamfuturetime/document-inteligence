"""Map a detached accepted artifact into ordered PNG label/value blocks."""

from collections.abc import Iterator

from docintel.domain.documents import DEFINITIONS, ProductExportArtifact
from docintel.domain.invoice import HEAD, Item
from docintel.exporting.png_layout import Paragraph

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


def _field(label, value, *, optional=False, metadata=False) -> Iterator[Paragraph]:
    if value is None or value == "":
        if not optional:
            raise ValueError("Required PNG field is missing")
        label += " (chưa có giá trị)" if value is None else " (chuỗi rỗng)"
        value = ""
    if type(value) not in (str, int):
        raise ValueError("PNG values must be exact text or integers")
    yield Paragraph(label, "metadata" if metadata else "label")
    yield Paragraph(str(value), "metadata" if metadata else "value", 24)


def report_content(artifact: ProductExportArtifact) -> Iterator[Paragraph]:
    data = artifact.data.model_dump()
    base = DEFINITIONS[artifact.document_type]
    keys = {field.field_id for field in base}
    v2 = artifact.schema_version == "2.0.0"
    if v2:
        if tuple(k for k, _ in INVOICE_HEADERS) != HEAD or tuple(
            k for k, _ in ITEM_FIELDS
        ) != tuple(Item.model_fields):
            raise ValueError("PNG invoice mapping does not match domain schema")
        keys.update(k for k, _ in INVOICE_HEADERS)
        keys.add("items")
        if any(set(item) != set(Item.model_fields) for item in data["items"]):
            raise ValueError("PNG item contains unmapped fields")
    if set(data) != keys:
        raise ValueError("PNG data contains unmapped fields")
    title = "Báo cáo hóa đơn" if artifact.document_type == "hoa_don" else "Báo cáo đơn đề nghị"
    yield Paragraph(title, "title", 24)
    if v2:
        yield Paragraph(
            "Quy ước: nhãn (chưa có giá trị) là null; nhãn (chuỗi rỗng) là văn bản rỗng. "
            "Giá trị 0 và văn bản null được giữ nguyên.",
            "metadata",
            24,
        )
    for field in base:
        yield from _field(field.label, data[field.field_id])
    if v2:
        for key, label in INVOICE_HEADERS:
            yield from _field(label, data[key], optional=True)
        yield Paragraph("Hàng hóa", "label", 24)
        if not data["items"]:
            yield Paragraph("Không có dòng hàng trong dữ liệu đã xác nhận.", "value", 24)
        for position, item in enumerate(data["items"], 1):
            yield Paragraph(f"Dòng hàng {position} · STT {item['line_no']}", "label", 24)
            for key, label in ITEM_FIELDS:
                yield from _field(label, item[key], optional=key != "line_no")
    yield Paragraph("Thông tin xuất", "label", 24)
    for label, value in (
        ("Loại tài liệu", artifact.document_type),
        ("Phiên bản dữ liệu", artifact.schema_version),
        ("Mã tài liệu", artifact.document_id),
        ("Mã lần xử lý", artifact.run_id),
        ("Bản sửa đổi", artifact.revision),
        ("Trạng thái review", artifact.review_status),
        ("Thời điểm xuất", artifact.exported_at.isoformat()),
        ("Nguồn dữ liệu", artifact.provenance.data_origin),
        ("Nguồn dự đoán", artifact.provenance.prediction_source),
    ):
        yield from _field(label, value, metadata=True)
