"""Synthetic EX-01 cases for the EX-04 workbook and presentation encoding."""

import re
from datetime import UTC, datetime
from io import BytesIO
from xml.etree import ElementTree
from zipfile import ZipFile

import pytest
from openpyxl import load_workbook
from openpyxl.worksheet import _writer

from docintel.domain.documents import ProductExportArtifact
from docintel.exporting.text import encode_text
from docintel.exporting.xlsx import XlsxCellLimitError, render_xlsx

INVOICE = {
    "invoice_number": "0000123",
    "invoice_date": "2026-12-09",
    "seller_name": "Đơn vị Nguyễn Ánh",
    "total_amount": 0,
    "currency": "VND",
}
APPLICATION = {
    "full_name": "Nguyễn Mẫu Ánh",
    "student_id": "0000123456",
    "date_of_birth": "2005-03-12",
    "class_name": "SE-01",
    "faculty": "Công nghệ thông tin",
    "request_content": "Đề nghị xác nhận dữ liệu mẫu.",
    "request_date": "2026-12-09",
}
META_KEYS = [
    "document_type",
    "schema_version",
    "document_id",
    "run_id",
    "revision",
    "review_status",
    "exported_at",
    "provenance.data_origin",
    "provenance.prediction_source",
]
MAIN_NS = "{http://schemas.openxmlformats.org/spreadsheetml/2006/main}"


def snapshot(kind="hoa_don", **changes):
    values = INVOICE if kind == "hoa_don" else APPLICATION
    return ProductExportArtifact.model_validate(
        {
            "document_type": kind,
            "document_id": "a" * 32,
            "run_id": "b" * 32,
            "revision": 3,
            "exported_at": datetime(2026, 12, 9, 3, 2, 1, tzinfo=UTC),
            "provenance": {"data_origin": "sample", "prediction_source": "model"},
            "data": {**values, **changes},
        }
    )


def workbook(payload):
    return load_workbook(BytesIO(payload), data_only=False)


def decode(value):
    # One substitution over the encoded input, never reinterpreting a replacement.
    return re.sub(
        r"\\(\\|u[0-9A-F]{4})",
        lambda match: "\\" if match[1] == "\\" else chr(int(match[1][1:], 16)),
        value,
    )


@pytest.mark.parametrize(
    ("kind", "headers", "values"),
    [
        (
            "hoa_don",
            ("Số hóa đơn", "Ngày hóa đơn", "Đơn vị bán hàng", "Tổng thanh toán", "Tiền tệ"),
            INVOICE,
        ),
        (
            "don_de_nghi",
            (
                "Họ và tên",
                "Mã sinh viên",
                "Ngày sinh",
                "Lớp",
                "Khoa",
                "Nội dung đề nghị",
                "Ngày làm đơn",
            ),
            APPLICATION,
        ),
    ],
)
def test_worksheet_mapping_and_metadata(kind, headers, values):
    artifact = snapshot(kind)
    book = workbook(render_xlsx(artifact))
    assert book.sheetnames == ["Du lieu", "Thong tin"]
    data, info = book.worksheets
    assert data.freeze_panes == "A2"
    assert list(data.values) == [headers, tuple(values.values())]
    assert all(cell.font.bold for cell in data[1])
    for sheet in book:
        assert sheet.sheet_state == "visible"
        assert not sheet.merged_cells
        for row in sheet:
            for cell in row:
                numeric = type(cell.value) is int
                assert cell.data_type == ("n" if numeric else "s")
                assert cell.number_format == ("0" if numeric else "@")
                assert cell.alignment.wrap_text and cell.alignment.vertical == "top"
                assert 0 < sheet.column_dimensions[cell.column_letter].width <= 64
    rows = list(info.values)
    assert rows[:10] == [
        ("Khóa", "Giá trị"),
        *zip(
            META_KEYS,
            [
                kind,
                "1.0.0",
                "a" * 32,
                "b" * 32,
                3,
                "confirmed",
                "2026-12-09T03:02:01+00:00",
                "sample",
                "model",
            ],
            strict=True,
        ),
    ]
    assert len(rows) == (12 if kind == "hoa_don" else 10)


@pytest.mark.parametrize(
    "amount", [0, 999_999_999_999_999, 1_000_000_000_000_000, 9_007_199_254_740_991]
)
def test_amount_numeric_and_exact_text(amount):
    payload = render_xlsx(snapshot(total_amount=amount))
    book = workbook(payload)
    cell = book["Du lieu"]["D2"]
    info = dict(list(book["Thong tin"].values)[1:])
    assert cell.data_type == "n" and cell.number_format == "0"
    assert info["data.total_amount_exact"] == str(amount)
    if amount <= 999_999_999_999_999:
        assert cell.value == amount and type(cell.value) is int
        assert info["xlsx.amount_precision"] == "exact_numeric"
        assert cell.comment is None and "xlsx.amount_warning" not in info
    else:
        assert cell.value == pytest.approx(amount, rel=1e-15)
        assert info["xlsx.amount_precision"] == "use_exact_text"
        assert cell.comment.text == info["xlsx.amount_warning"]
        assert "data.total_amount_exact" in cell.comment.text
    with ZipFile(BytesIO(payload)) as archive:
        sheet = ElementTree.fromstring(archive.read("xl/worksheets/sheet1.xml"))
        assert sheet.find(f".//{MAIN_NS}c[@r='D2']").get("t") == "n"


@pytest.mark.parametrize(
    "source",
    [
        "=1+1",
        "+SUM(A1:A2)",
        "-1+2",
        "@SUM(A1:A2)",
        "https://example.org/",
        "=\u0001",
        "A_x0001_x005F_B",
        "A_x0041_B",
        "A_x005F_B",
    ],
)
def test_literal_strings_and_ooxml_safety(source):
    payload = render_xlsx(snapshot(seller_name=source))
    cell = workbook(payload)["Du lieu"]["C2"]
    assert cell.value == encode_text(source)
    assert cell.data_type == "s" and cell.hyperlink is None
    with ZipFile(BytesIO(payload)) as archive:
        assert not any(
            "externalLink" in name or "vbaProject" in name for name in archive.namelist()
        )
        for name in archive.namelist():
            if name.startswith("xl/worksheets/") and name.endswith(".xml"):
                sheet = ElementTree.fromstring(archive.read(name))
                assert sheet.find(f".//{MAIN_NS}f") is None
                assert sheet.find(f".//{MAIN_NS}hyperlink") is None
                assert all(
                    not re.search(r"_x[0-9a-fA-F]{4}_", node.text or "")
                    for node in sheet.iter(f"{MAIN_NS}t")
                )
            if name.endswith(".rels"):
                rels = ElementTree.fromstring(archive.read(name))
                assert all(rel.get("TargetMode") != "External" for rel in rels)


@pytest.mark.parametrize(
    ("source", "expected"),
    [
        ("A\x01B", r"A\u0001B"),
        (r"A\u0001B", r"A\\u0001B"),
        ("A\x01" + r"\u0001B", r"A\u0001\\u0001B"),
        ("\\", "\\\\"),
        (r"A\u007F\uFFFE\qB", r"A\\u007F\\uFFFE\\qB"),
        ("Ánh😀𐐀", "Ánh😀𐐀"),
        ("A_x0001_B", "A_x0001_B"),
    ],
)
def test_encoding_roundtrip_in_both_document_types(source, expected):
    assert encode_text(source) == expected
    for kind, field, coordinate in (
        ("hoa_don", "seller_name", "C2"),
        ("don_de_nghi", "request_content", "F2"),
    ):
        cell = workbook(render_xlsx(snapshot(kind, **{field: source})))["Du lieu"][coordinate]
        assert cell.value == expected
        assert decode(cell.value) == source


def test_all_escape_scalars_and_invalid_surrogates():
    reserved = [*range(0x20), *range(0x7F, 0xA0), 0xFFFE, 0xFFFF]
    source = "".join(map(chr, reserved))
    assert encode_text(source) == "".join(f"\\u{code:04X}" for code in reserved)
    assert decode(encode_text(source)) == source
    for surrogate in ("\ud800", "\udfff"):
        artifact = snapshot().model_copy(
            update={"data": snapshot().data.model_copy(update={"seller_name": surrogate})}
        )
        with pytest.raises(ValueError, match="surrogate") as error:
            render_xlsx(artifact)
        assert not isinstance(error.value, XlsxCellLimitError)


@pytest.mark.parametrize(
    "source",
    [
        "M" * 15992 + " HẾT-ĐƠN",
        "\\" * 16000,
        "\x01" * 5461 + "B",
        "😀" * 15_000 + "\x01" * 461 + "B",
    ],
    ids=["long-token", "backslashes", "bmp-boundary", "utf16-boundary"],
)
def test_keeps_long_content_and_cell_boundary(source):
    cell = workbook(render_xlsx(snapshot("don_de_nghi", request_content=source)))["Du lieu"]["F2"]
    assert cell.value == encode_text(source)
    assert decode(cell.value) == source


@pytest.mark.parametrize(
    "source",
    ["\x01" * 5461 + "BC", "\x01" * 16000, "😀" * 15_000 + "\x01" * 461 + "BC"],
    ids=["bmp-overflow", "all-controls", "utf16-overflow"],
)
def test_rejects_cell_overflow_after_encoding(source):
    with pytest.raises(XlsxCellLimitError, match="cell limit"):
        render_xlsx(snapshot("don_de_nghi", request_content=source))


def test_serializes_worksheets_without_temporary_files(monkeypatch):
    def no_tempfile():
        pytest.fail("XLSX serialization attempted to create a temporary sheet file")

    monkeypatch.setattr(_writer, "create_temporary_file", no_tempfile)
    book = workbook(render_xlsx(snapshot(total_amount=9_007_199_254_740_991)))
    assert book["Du lieu"]["D2"].comment is not None
