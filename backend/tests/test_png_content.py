"""Mapping checks compare inputs to the draw plan, not OCR of a rendered PNG."""

import pytest
from test_export_docx import snapshot
from test_export_xlsx_v2 import snapshot_v2

from docintel.domain.documents import DEFINITIONS
from docintel.exporting.png_content import INVOICE_HEADERS, ITEM_FIELDS, report_content


@pytest.mark.parametrize("kind", ["hoa_don", "don_de_nghi"])
def test_legacy_mapping_and_all_metadata_match_same_artifact(kind):
    artifact = snapshot(kind)
    before = artifact.model_dump_json()
    content = list(report_content(artifact))
    fields = DEFINITIONS[kind]
    assert [
        (p.text, v.text)
        for p, v in zip(
            content[1 : 1 + 2 * len(fields) : 2], content[2 : 2 + 2 * len(fields) : 2], strict=True
        )
    ] == [(f.label, str(artifact.data.model_dump()[f.field_id])) for f in fields]
    assert [p.text for p in content[-18:][1::2]] == [
        artifact.document_type,
        artifact.schema_version,
        artifact.document_id,
        artifact.run_id,
        str(artifact.revision),
        artifact.review_status,
        artifact.exported_at.isoformat(),
        artifact.provenance.data_origin,
        artifact.provenance.prediction_source,
    ]
    assert artifact.model_dump_json() == before


def test_v2_mapping_has_all_headers_and_every_item_in_persisted_order():
    base = snapshot_v2().data.items[0].model_dump()
    items = [
        dict(base, line_no=n, product_code="000DUP", product_name=f"Mẫu {n}") for n in (8, 3, 9)
    ]
    artifact = snapshot_v2(items=items)
    content = list(report_content(artifact))
    mapping = tuple((f.field_id, f.label) for f in DEFINITIONS["hoa_don"]) + INVOICE_HEADERS
    assert len(mapping) == 21 and len(ITEM_FIELDS) == 8
    assert {k for k, _ in mapping} | {"items"} == set(artifact.data.model_dump())
    headers = content[2:44]
    for (key, label), name, value in zip(mapping, headers[::2], headers[1::2], strict=True):
        actual = artifact.data.model_dump()[key]
        assert name.text.startswith(label)
        assert value.text == ("" if actual is None else str(actual))
    start = 45
    for position, item in enumerate(items, 1):
        assert content[start].text == f"Dòng hàng {position} · STT {item['line_no']}"
        block = content[start + 1 : start + 17]
        for (key, label), name, value in zip(ITEM_FIELDS, block[::2], block[1::2], strict=True):
            assert name.text.startswith(label)
            assert value.text == ("" if item[key] is None else str(item[key]))
        start += 17


def test_empty_items_are_explicit_without_fabrication():
    content = list(report_content(snapshot_v2(items=[])))
    assert any(p.text == "Không có dòng hàng trong dữ liệu đã xác nhận." for p in content)
    assert not any(p.text.startswith("Dòng hàng ") for p in content)


@pytest.mark.parametrize("value", [None, "", "0", "null", "00000000", "=1+1 <Ánh>"])
def test_optional_states_do_not_collide_with_literal_values(value):
    base = snapshot_v2().data.items[0].model_dump()
    content = list(
        report_content(snapshot_v2(buyer_name=value, items=[dict(base, product_code=value)]))
    )
    suffix = " (chưa có giá trị)" if value is None else " (chuỗi rỗng)" if value == "" else ""
    for label in ("Tên bên mua", "Mã hàng"):
        index = next(i for i, p in enumerate(content) if p.text == label + suffix)
        assert content[index + 1].text == ("" if value is None else value)


def test_exact_decimal_zero_and_integer_money_are_not_recalculated():
    base = snapshot_v2().data.items[0].model_dump()
    artifact = snapshot_v2(
        total_amount=9007199254740991,
        subtotal=None,
        tax_rate="0000.00000000",
        items=[
            dict(
                base,
                quantity="0001.25000000",
                unit_price=9007199254740991,
                discount_amount=0,
                line_amount=None,
            )
        ],
    )
    content = list(report_content(artifact))
    for label, value in (
        ("Tổng thanh toán", "9007199254740991"),
        ("Tổng tiền hàng (chưa có giá trị)", ""),
        ("Thuế suất (%)", "0000.00000000"),
        ("Số lượng", "0001.25000000"),
        ("Giảm giá", "0"),
        ("Thành tiền (chưa có giá trị)", ""),
    ):
        index = next(i for i, p in enumerate(content) if p.text == label)
        assert content[index + 1].text == value


@pytest.mark.parametrize("name", ["INVOICE_HEADERS", "ITEM_FIELDS"])
def test_mapping_rejects_missing_duplicate_or_future_fields(monkeypatch, name):
    from docintel.exporting import png_content

    mapping = getattr(png_content, name)
    for bad in (mapping[:-1], (*mapping, mapping[0]), (*mapping, ("future_field", "Mới"))):
        monkeypatch.setattr(png_content, name, bad)
        with pytest.raises(ValueError, match="mapping does not match"):
            list(png_content.report_content(snapshot_v2()))
