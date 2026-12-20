"""Map an accepted snapshot to ordered report sections without presentation encoding."""

from dataclasses import dataclass

from docintel.domain.documents import DEFINITIONS, ProductExportArtifact
from docintel.domain.invoice import HEAD, Item
from docintel.exporting.docx import INVOICE_HEADERS, ITEM_FIELDS


@dataclass(frozen=True)
class ReportField:
    key: str
    label: str
    value: str


@dataclass(frozen=True)
class ReportSection:
    key: str
    title: str
    fields: tuple[ReportField, ...]
    notice: str = ""


def _fields(mapping, data, *, optional=False):
    for key, label in mapping:
        value = data[key]
        if optional and value is None:
            label, value = label + " (chưa có giá trị)", ""
        elif optional and value == "":
            label += " (chuỗi rỗng)"
        if type(value) not in (str, int):
            raise ValueError("PPTX values must be exact text or integers")
        yield ReportField(key, label, str(value))


def report_sections(artifact: ProductExportArtifact) -> tuple[ReportSection, ...]:
    data = artifact.data.model_dump()
    base = tuple((field.field_id, field.label) for field in DEFINITIONS[artifact.document_type])
    keys = {key for key, _ in base}
    v2 = artifact.schema_version == "2.0.0"
    if v2:
        if tuple(key for key, _ in INVOICE_HEADERS) != HEAD or tuple(
            key for key, _ in ITEM_FIELDS
        ) != tuple(Item.model_fields):
            raise ValueError("PPTX mapping does not match the invoice schema")
        keys.update(key for key, _ in INVOICE_HEADERS)
        keys.add("items")
        if any(set(item) != set(Item.model_fields) for item in data["items"]):
            raise ValueError("PPTX item contains unmapped fields")
    if set(data) != keys:
        raise ValueError("PPTX data contains unmapped fields")
    metadata = (
        ReportField("document_type", "Loại tài liệu", artifact.document_type),
        ReportField("schema_version", "Phiên bản dữ liệu", artifact.schema_version),
        ReportField("document_id", "Mã tài liệu", artifact.document_id),
        ReportField("run_id", "Mã lần xử lý", artifact.run_id),
        ReportField("revision", "Bản sửa đổi", str(artifact.revision)),
        ReportField("review_status", "Trạng thái review", artifact.review_status),
        ReportField("exported_at", "Thời điểm xuất", artifact.exported_at.isoformat()),
        ReportField("data_origin", "Nguồn dữ liệu", artifact.provenance.data_origin),
        ReportField("prediction_source", "Nguồn dự đoán", artifact.provenance.prediction_source),
    )
    fields = tuple(_fields(base, data))
    if v2:
        fields += tuple(_fields(INVOICE_HEADERS, data, optional=True))
    sections = [
        ReportSection("metadata", "Thông tin xuất", metadata),
        ReportSection("data", "Dữ liệu đã xác nhận", fields),
    ]
    if v2:
        for position, item in enumerate(data["items"], 1):
            sections.append(
                ReportSection(
                    f"item:{position}",
                    f"Dòng hàng {position} · STT {item['line_no']}",
                    tuple(_fields(ITEM_FIELDS, item, optional=True)),
                )
            )
        if not data["items"]:
            sections.append(
                ReportSection(
                    "items", "Hàng hóa", (), "Không có dòng hàng trong dữ liệu đã xác nhận."
                )
            )
    return tuple(sections)
