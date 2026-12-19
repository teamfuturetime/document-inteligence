"""Roundtrip the complete persisted v2 invoice without changing v1 workbooks."""

import json

from test_export_xlsx import workbook

from docintel.config import ROOT
from docintel.domain.documents import ProductExportArtifact
from docintel.domain.invoice import HEAD, Item
from docintel.exporting.xlsx import INVOICE_HEADERS, ITEM_COLUMNS, render_xlsx


def snapshot_v2(**changes):
    payload = json.loads((ROOT / "contracts/examples/invoice-v2.json").read_text(encoding="utf-8"))
    payload["data"].update(changes)
    return ProductExportArtifact.model_validate_json(json.dumps(payload))


def test_all_v2_headers_keep_schema_values_and_literal_types():
    artifact = snapshot_v2(
        invoice_time="09:05",
        seller_address="Số 01 Nguyễn Ánh",
        seller_tax_id="0000123",
        seller_phone="0012345678",
        buyer_name="=Mẫu",
        buyer_address="Địa chỉ người mua",
        buyer_tax_id="0000099",
        discount_amount=0,
        tax_rate="0001.25000000",
        tax_amount=0,
        tax_included="yes",
        service_fee=0,
        payment_method="Tiền mặt",
        cash_received=1000000,
        change_amount=0,
    )
    assert tuple(key for key, _ in INVOICE_HEADERS) == HEAD
    book = workbook(render_xlsx(artifact))
    sheet = book["Du lieu"]
    assert sheet.max_column == 21 and sheet.max_row == 2
    assert tuple(cell.value for cell in sheet[1][5:]) == (
        "Giờ (HH:mm)",
        "Địa chỉ bên bán",
        "MST bên bán",
        "Số điện thoại",
        "Tên bên mua",
        "Địa chỉ bên mua",
        "MST bên mua",
        "Tổng tiền hàng",
        "Giảm giá toàn đơn",
        "Thuế suất (%)",
        "Tiền thuế",
        "Giá đã gồm thuế",
        "Phí dịch vụ",
        "Thanh toán bằng",
        "Tiền khách đưa",
        "Tiền thừa",
    )
    assert tuple(cell.value for cell in sheet[2][5:]) == tuple(
        getattr(artifact.data, key) for key in HEAD
    )
    assert sheet["H2"].data_type == "s" and sheet["H2"].value == "0000123"
    assert sheet["O2"].data_type == "s" and sheet["O2"].value == "0001.25000000"
    assert sheet["N2"].data_type == "n" and sheet["N2"].value == 0
    assert sheet["J2"].data_type == "s" and sheet["J2"].value == "=Mẫu"
    assert dict(list(book["Thong tin"].values)[1:])["schema_version"] == "2.0.0"


def test_optional_v2_headers_remain_null_instead_of_machine_values():
    book = workbook(render_xlsx(snapshot_v2(buyer_name=None, tax_rate=None, tax_amount=None)))
    assert [book["Du lieu"][cell].value for cell in ("J2", "O2", "P2")] == [None, None, None]


def test_all_eight_item_fields_preserve_duplicate_codes_order_and_decimal_text():
    items = [
        {
            "line_no": 9,
            "product_code": "001",
            "product_name": "Áo Nguyễn Ánh",
            "unit": "cái",
            "quantity": "0001.50000000",
            "unit_price": 0,
            "discount_amount": 0,
            "line_amount": 0,
        },
        {
            "line_no": 3,
            "product_code": "001",
            "product_name": None,
            "unit": None,
            "quantity": None,
            "unit_price": None,
            "discount_amount": None,
            "line_amount": None,
        },
    ]
    artifact = snapshot_v2(items=items)
    book = workbook(render_xlsx(artifact))
    assert book.sheetnames == ["Du lieu", "Thong tin", "Hang hoa"]
    assert tuple(key for key, _ in ITEM_COLUMNS) == tuple(Item.model_fields)
    sheet = book["Hang hoa"]
    assert sheet.freeze_panes == "A2"
    assert list(sheet.values) == [
        ("STT", "Mã hàng", "Tên hàng", "Đơn vị", "Số lượng", "Đơn giá", "Giảm giá", "Thành tiền"),
        (9, "001", "Áo Nguyễn Ánh", "cái", "0001.50000000", 0, 0, 0),
        (3, "001", None, None, None, None, None, None),
    ]
    assert sheet["E2"].data_type == "s" and sheet["E2"].number_format == "@"
    assert sheet["B2"].data_type == "s" and sheet["F2"].data_type == "n"
    assert artifact.data.items[0].line_no == 9


def test_empty_items_have_headers_without_invented_rows():
    book = workbook(render_xlsx(snapshot_v2(items=[])))
    sheet = book["Hang hoa"]
    assert sheet.max_row == 1 and sheet.max_column == 8
