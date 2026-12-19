"""Read back the editable report against the exact accepted v2 artifact."""

from test_export_docx import read_report, rows
from test_export_xlsx_v2 import snapshot_v2

from docintel.domain.documents import DEFINITIONS
from docintel.domain.invoice import HEAD, Item
from docintel.exporting.docx import INVOICE_HEADERS, ITEM_FIELDS
from docintel.exporting.text import encode_text


def expected(mapping, data):
    return [
        (
            label
            + (
                " (chưa có giá trị)"
                if data[key] is None
                else " (chuỗi rỗng)"
                if data[key] == ""
                else ""
            ),
            "" if data[key] is None else encode_text(str(data[key])),
        )
        for key, label in mapping
    ]


def test_full_header_mapping_is_read_back_in_schema_order():
    artifact = snapshot_v2(seller_tax_id="0000", tax_rate="0001.25000000", buyer_name="null")
    data = artifact.data.model_dump()
    mapping = tuple((f.field_id, f.label) for f in DEFINITIONS["hoa_don"]) + INVOICE_HEADERS
    assert tuple(k for k, _ in INVOICE_HEADERS) == HEAD
    assert len(mapping) == 21
    assert rows(read_report(artifact).tables[0]) == [
        ("Trường", "Giá trị"),
        *expected(mapping, data),
    ]


def test_items_preserve_order_duplicate_codes_and_nonsequential_line_numbers():
    base = snapshot_v2().data.items[0].model_dump()
    items = [dict(base, line_no=n, product_code="0000", product_name=f"Mẫu {n}") for n in (9, 2, 7)]
    artifact = snapshot_v2(items=items)
    report = read_report(artifact)
    assert tuple(key for key, _ in ITEM_FIELDS) == tuple(Item.model_fields)
    assert len(report.tables) == 5
    for table, item in zip(report.tables[1:-1], items, strict=True):
        assert rows(table) == [("Trường hàng hóa", "Giá trị"), *expected(ITEM_FIELDS, item)]
    headings = [p.text for p in report.paragraphs if p.text.startswith("Dòng hàng")]
    assert headings == [f"Dòng hàng {i} · STT {n}" for i, n in enumerate((9, 2, 7), 1)]


def test_empty_items_are_described_without_fabricated_rows():
    report = read_report(snapshot_v2(items=[]))
    assert len(report.tables) == 2
    assert "Không có dòng hàng trong dữ liệu đã xác nhận." in [p.text for p in report.paragraphs]
