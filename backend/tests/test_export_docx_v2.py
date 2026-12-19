"""Read back the editable report against the exact accepted v2 artifact."""

from test_export_docx import read_report, rows
from test_export_xlsx_v2 import snapshot_v2

from docintel.domain.documents import DEFINITIONS
from docintel.domain.invoice import HEAD
from docintel.exporting.docx import INVOICE_HEADERS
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
