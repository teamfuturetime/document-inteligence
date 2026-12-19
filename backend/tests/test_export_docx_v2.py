"""Read back the editable report against the exact accepted v2 artifact."""

import pytest
from docx.oxml.ns import qn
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
    for position, (table, item) in enumerate(zip(report.tables[1:-1], items, strict=True), 1):
        assert rows(table) == [
            (f"Dòng {position} · STT {item['line_no']}", "Giá trị"),
            *expected(ITEM_FIELDS, item),
        ]
    headings = [p.text for p in report.paragraphs if p.text.startswith("Dòng hàng")]
    assert headings == [f"Dòng hàng {i} · STT {n}" for i, n in enumerate((9, 2, 7), 1)]


def test_empty_items_are_described_without_fabricated_rows():
    report = read_report(snapshot_v2(items=[]))
    assert len(report.tables) == 2
    assert "Không có dòng hàng trong dữ liệu đã xác nhận." in [p.text for p in report.paragraphs]


@pytest.mark.parametrize("value", [None, "", "0", "null", "0000000", "=1+1"])
def test_optional_states_do_not_collide_with_literal_data(value):
    base = snapshot_v2().data.items[0].model_dump()
    artifact = snapshot_v2(buyer_name=value, items=[dict(base, product_code=value)])
    report = read_report(artifact)
    assert expected((("buyer_name", "Tên bên mua"),), {"buyer_name": value})[0] in rows(
        report.tables[0]
    )
    assert expected((("product_code", "Mã hàng"),), {"product_code": value})[0] in rows(
        report.tables[1]
    )
    assert any("Quy ước:" in p.text for p in report.paragraphs)


def test_exact_numbers_have_no_float_conversion_or_derived_totals():
    base = snapshot_v2().data.items[0].model_dump()
    artifact = snapshot_v2(
        total_amount=9007199254740991,
        subtotal=None,
        tax_rate="0000.00000000",
        items=[
            dict(
                base,
                quantity="0000000000000001.25000000",
                unit_price=9007199254740991,
                discount_amount=0,
                line_amount=None,
            )
        ],
    )
    report = read_report(artifact)
    assert ("Tổng thanh toán", "9007199254740991") in rows(report.tables[0])
    assert ("Tổng tiền hàng (chưa có giá trị)", "") in rows(report.tables[0])
    assert ("Thuế suất (%)", "0000.00000000") in rows(report.tables[0])
    assert ("Số lượng", "0000000000000001.25000000") in rows(report.tables[1])
    assert ("Đơn giá", "9007199254740991") in rows(report.tables[1])
    assert ("Giảm giá", "0") in rows(report.tables[1])
    assert ("Thành tiền (chưa có giá trị)", "") in rows(report.tables[1])


def test_long_items_continue_with_labels_and_repeated_identity_without_data_loss():
    text = ("Nguyễn Ánh & <mẫu> " * 120) + ("W" * 16000) + " CUỐI-ITEM"
    base = snapshot_v2().data.items[0].model_dump()
    report = read_report(snapshot_v2(items=[dict(base, line_no=19, product_name=text)]))
    table = report.tables[1]
    assert rows(table)[0] == ("Dòng 1 · STT 19", "Giá trị")
    assert table.rows[0]._tr.trPr.find(qn("w:tblHeader")) is not None
    pieces = [(label, value) for label, value in rows(table) if label.startswith("Tên hàng")]
    assert len(pieces) > 30
    assert pieces[0][0] == "Tên hàng"
    assert all(label == "Tên hàng (tiếp)" for label, _ in pieces[1:])
    assert "".join(value for _, value in pieces) == encode_text(text)
    assert all(len(row.cells) == 2 for row in table.rows)
    assert not table._tbl.xpath(".//w:trHeight | .//w:noWrap | .//w:br")
    for row in table.rows[1:]:
        if row.cells[0].text.startswith("Tên hàng"):
            assert row._tr.trPr.find(qn("w:cantSplit")) is not None
    assert all(
        p.style.paragraph_format.keep_with_next
        for p in report.paragraphs
        if p.style.name == "Heading 1"
    )


@pytest.mark.parametrize("mapping", ["INVOICE_HEADERS", "ITEM_FIELDS"])
def test_mapping_guard_rejects_missing_future_or_duplicate_mapping(monkeypatch, mapping):
    import docintel.exporting.docx as renderer

    original = getattr(renderer, mapping)
    for replacement in (
        original[:-1],
        (*original, ("future_field", "Mới")),
        (*original, original[0]),
    ):
        monkeypatch.setattr(renderer, mapping, replacement)
        with pytest.raises(ValueError, match="mapping does not match"):
            renderer.render_docx(snapshot_v2())


def test_v2_short_null_labels_cannot_split_away_from_their_value():
    report = read_report(snapshot_v2(buyer_name=None))
    for table in report.tables:
        for row in table.rows:
            assert row._tr.trPr.find(qn("w:cantSplit")) is not None
            assert not row._tr.xpath(".//w:trHeight | .//w:noWrap")


def test_mapping_guard_checks_actual_serialized_keys():
    from docintel.exporting.docx import _check_mapping

    artifact = snapshot_v2()
    data = artifact.data.model_dump()
    data["future_field"] = "must not disappear"
    with pytest.raises(ValueError, match="unmapped fields"):
        _check_mapping(artifact, data)
    del data["future_field"]
    data["items"][0]["future_item"] = "must not disappear"
    with pytest.raises(ValueError, match="unmapped fields"):
        _check_mapping(artifact, data)


@pytest.mark.parametrize(
    "source",
    [
        "Nguyễn Ánh 👩‍💻 e\u0301 \u200b & <xml>",
        "A\x00\x1f\x7f\x85\ufffe\uffffB\\u0000\\",
        '=HYPERLINK("https://example.invalid", "Mẫu")',
    ],
)
def test_v2_unicode_is_encoded_once_without_external_package_content(source):
    from io import BytesIO
    from xml.etree import ElementTree
    from zipfile import ZipFile

    from docintel.exporting.docx import render_docx

    base = snapshot_v2().data.items[0].model_dump()
    artifact = snapshot_v2(seller_address=source, items=[dict(base, product_name=source)])
    before = artifact.model_dump_json()
    payload = render_docx(artifact)
    report = read_report(artifact)
    assert ("Địa chỉ bên bán", encode_text(source)) in rows(report.tables[0])
    assert ("Tên hàng", encode_text(source)) in rows(report.tables[1])
    with ZipFile(BytesIO(payload)) as package:
        assert package.testzip() is None
        for part in package.namelist():
            assert not part.startswith(("word/media/", "word/embeddings/"))
            assert "vbaproject" not in part.lower()
            if part.endswith(".rels"):
                assert all(
                    rel.get("TargetMode") != "External"
                    for rel in ElementTree.fromstring(package.read(part))
                )
        body = package.read("word/document.xml")
        assert b"<w:hyperlink" not in body and b"<w:instrText" not in body
        assert b"<w:fldSimple" not in body
    assert artifact.model_dump_json() == before
