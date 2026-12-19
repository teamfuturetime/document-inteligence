from datetime import datetime
from io import BytesIO
from xml.etree import ElementTree
from zipfile import ZipFile

import pytest
from docx import Document
from docx.document import Document as WordDocument
from docx.enum.section import WD_ORIENT
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT
from docx.shared import Mm, Pt
from pydantic import ValidationError

from docintel.domain.documents import ProductExportArtifact
from docintel.exporting.docx import render_docx

INVOICE = {
    "invoice_number": "0000123",
    "invoice_date": "2026-12-09",
    "seller_name": "Công ty Mẫu Ánh Dương",
    "total_amount": 9_007_199_254_740_991,
    "currency": "VND",
}
APPLICATION = {
    "full_name": "Nguyễn Mẫu Ánh",
    "student_id": "0000123456",
    "date_of_birth": "2005-02-28",
    "class_name": "Kỹ thuật 01",
    "faculty": "Công nghệ thông tin",
    "request_content": "Đề nghị xác nhận dữ liệu mẫu.",
    "request_date": "2026-12-09",
}


def snapshot(document_type="hoa_don", *, origin="synthetic", **overrides):
    return ProductExportArtifact.model_validate(
        {
            "document_type": document_type,
            "document_id": "document-0001",
            "run_id": "run-0002",
            "revision": 3,
            "data": {**(INVOICE if document_type == "hoa_don" else APPLICATION), **overrides},
            "provenance": {"data_origin": origin, "prediction_source": "fixture"},
            "exported_at": datetime.fromisoformat("2026-12-09T10:20:30.123456+07:00"),
        }
    )


def read_report(artifact):
    return Document(BytesIO(render_docx(artifact)))


def rows(table):
    return [tuple(logical_text(cell) for cell in row.cells) for row in table.rows]


def logical_text(cell):
    return "\n".join(
        "".join(run.text for run in paragraph.runs if run.style.name != "Export Soft Break")
        for paragraph in cell.paragraphs
    )


@pytest.mark.parametrize("amount", [0, 999_999_999_999_999, 9_007_199_254_740_991])
def test_invoice_fields_are_editable_text_in_definition_order(amount):
    document = read_report(snapshot(total_amount=amount))
    assert document.paragraphs[0].text == "Báo cáo hóa đơn"
    assert rows(document.tables[0]) == [
        ("Trường", "Giá trị"),
        ("Số hóa đơn", "0000123"),
        ("Ngày hóa đơn", "2026-12-09"),
        ("Đơn vị bán hàng", "Công ty Mẫu Ánh Dương"),
        ("Tổng thanh toán", str(amount)),
        ("Tiền tệ", "VND"),
    ]


def test_application_fields_are_editable_text_in_definition_order():
    document = read_report(snapshot("don_de_nghi", origin="sample"))
    assert document.paragraphs[0].text == "Báo cáo đơn đề nghị"
    assert document.paragraphs[1].text == "Loại tài liệu: don_de_nghi · Nguồn dữ liệu: sample"
    assert rows(document.tables[0]) == [
        ("Trường", "Giá trị"),
        ("Họ và tên", "Nguyễn Mẫu Ánh"),
        ("Mã sinh viên", "0000123456"),
        ("Ngày sinh", "2005-02-28"),
        ("Lớp", "Kỹ thuật 01"),
        ("Khoa", "Công nghệ thông tin"),
        ("Nội dung đề nghị", "Đề nghị xác nhận dữ liệu mẫu."),
        ("Ngày làm đơn", "2026-12-09"),
    ]


@pytest.mark.parametrize("document_type", ["hoa_don", "don_de_nghi"])
def test_a4_layout_and_snapshot_metadata(document_type):
    artifact = snapshot(document_type)
    document = read_report(artifact)
    section = document.sections[0]
    assert section.orientation == WD_ORIENT.PORTRAIT
    assert (section.page_width.twips, section.page_height.twips) == (Mm(210).twips, Mm(297).twips)
    assert all(
        margin.twips == Mm(20).twips
        for margin in (
            section.top_margin,
            section.bottom_margin,
            section.left_margin,
            section.right_margin,
        )
    )
    assert document.styles["Normal"].font.name == "Noto Sans"
    assert document.styles["Normal"].font.size == Pt(11)
    assert document.styles["Title"].font.name == "Noto Sans"
    assert document.styles["Title"].font.size == Pt(18)
    assert document.styles["Title"].font.bold
    assert document.paragraphs[-1].text == "Thông tin xuất"
    assert rows(document.tables[1]) == [
        ("Thông tin", "Giá trị"),
        ("Loại tài liệu", document_type),
        ("Phiên bản dữ liệu", "1.0.0"),
        ("Mã tài liệu", "document-0001"),
        ("Mã lần xử lý", "run-0002"),
        ("Bản sửa đổi", "3"),
        ("Trạng thái review", "confirmed"),
        ("Thời điểm xuất", "2026-12-09T10:20:30.123456+07:00"),
        ("Nguồn dữ liệu", "synthetic"),
        ("Nguồn dự đoán", "fixture"),
    ]
    for table in document.tables:
        assert not table.autofit
        assert [column.width.twips for column in table.columns] == [Mm(50).twips, Mm(120).twips]
        assert table.rows[0]._tr.xpath("./w:trPr/w:tblHeader")
        assert not table._tbl.xpath(".//w:cantSplit | .//w:trHeight | .//w:noWrap")
        assert table.cell(1, 1).vertical_alignment == WD_CELL_VERTICAL_ALIGNMENT.TOP
    assert section.footer.paragraphs[0]._p.xpath("./w:fldSimple/@w:instr") == ["PAGE"]


@pytest.mark.parametrize(
    ("kind", "field"), [("hoa_don", "seller_name"), ("don_de_nghi", "request_content")]
)
def test_required_null_cannot_be_rendered_as_a_confirmed_value(kind, field):
    with pytest.raises(ValidationError):
        snapshot(kind, **{field: None})
    artifact = snapshot(kind)
    invalid = artifact.model_copy(update={"data": artifact.data.model_copy(update={field: None})})
    with pytest.raises(ValueError, match="required confirmed export field is null"):
        render_docx(invalid)


@pytest.mark.parametrize(
    "content",
    ["Đề nghị xác nhận dữ liệu mẫu. " * 500 + "HẾT-ĐƠN", "M" * 15992 + " HẾT-ĐƠN"],
    ids=["paragraph", "unbroken-token"],
)
def test_long_content_survives_natural_pagination_layout(content):
    document = read_report(snapshot("don_de_nghi", request_content=content))
    table = document.tables[0]
    fragments = table.rows[6:-1]
    assert len(fragments) > 1
    assert fragments[0].cells[0].text == "Nội dung đề nghị"
    assert all(row.cells[0].text == "Nội dung đề nghị (tiếp)" for row in fragments[1:])
    assert "".join(logical_text(row.cells[1]) for row in fragments) == content
    assert fragments[-1].cells[1].text.endswith("HẾT-ĐƠN")
    assert any("\u200b" in row.cells[1].text for row in fragments) == content.startswith("M")
    assert all(row._tr.xpath("./w:trPr/w:cantSplit") for row in fragments)
    assert not table._tbl.xpath(".//w:br | .//w:trHeight")


def test_soft_breaks_do_not_split_escape_tokens_or_graphemes():
    emoji = "👩\u200d🔬"
    source = "M" * 23 + "\x01" + "N" * 17 + "\\" + emoji * 18 + "\u200bHẾT"
    document = read_report(snapshot("don_de_nghi", request_content=source))
    cell = document.tables[0].cell(6, 1)
    chunks = [run.text for run in cell.paragraphs[0].runs if run.style.name != "Export Soft Break"]
    assert chunks[0] == "M" * 23
    assert chunks[1].startswith(r"\u0001")
    assert chunks[2].startswith("\\\\" + emoji)
    assert sum(chunk.count(emoji) for chunk in chunks) == 18
    assert logical_text(cell) == "M" * 23 + r"\u0001" + "N" * 17 + "\\\\" + emoji * 18 + "\u200bHẾT"


def test_continuation_rows_preserve_encoded_control_sequences():
    document = read_report(snapshot("don_de_nghi", request_content="\x01" * 200))
    fragments = [logical_text(row.cells[1]) for row in document.tables[0].rows[6:-1]]
    assert len(fragments) > 1
    assert all(fragment.replace(r"\u0001", "") == "" for fragment in fragments)
    assert "".join(fragments) == r"\u0001" * 200


@pytest.mark.parametrize(
    ("source", "encoded"),
    [
        ("A\x01B", r"A\u0001B"),
        (r"A\u0001B", r"A\\u0001B"),
        ("\\", r"\\"),
        ("\x00\x7f\x85\ufffe\uffff", r"\u0000\u007F\u0085\uFFFE\uFFFF"),
        ("Ā𐐷😀", "Ā𐐷😀"),
    ],
)
def test_presentation_encoding_applies_to_fields_and_metadata(source, encoded):
    artifact = snapshot()
    artifact = artifact.model_copy(
        update={
            "document_id": source,
            "data": artifact.data.model_copy(update={"seller_name": source}),
        }
    )
    document = read_report(artifact)
    assert logical_text(document.tables[0].cell(3, 1)) == encoded
    assert logical_text(document.tables[1].cell(3, 1)) == encoded
    assert artifact.document_id == artifact.data.seller_name == source


def test_docx_package_contains_literal_text_and_only_internal_relationships():
    literal = '=1+1 <tag attr="*&"> https://example.invalid/document'
    payload = render_docx(snapshot(seller_name=literal))
    with ZipFile(BytesIO(payload)) as package:
        assert package.testzip() is None
        parts = package.namelist()
        assert not any(
            part.startswith(("word/media/", "word/embeddings/")) or "vbaproject" in part.lower()
            for part in parts
        )
        for part in parts:
            if part.endswith(".rels"):
                assert all(
                    rel.get("TargetMode") != "External"
                    for rel in ElementTree.fromstring(package.read(part))
                )
        body = package.read("word/document.xml")
        assert b"&lt;tag" in body and b"&amp;" in body
        assert b"<w:hyperlink" not in body
        assert b"<w:instrText" not in body and b"<w:fldSimple" not in body
    document = Document(BytesIO(payload))
    assert logical_text(document.tables[0].cell(3, 1)) == literal


@pytest.mark.parametrize("surrogate", ["\ud800", "\udfff"])
def test_invalid_unicode_fails_before_serialization(monkeypatch, surrogate):
    def unexpected_save(*args):
        pytest.fail("The renderer attempted to serialize invalid Unicode")

    monkeypatch.setattr(WordDocument, "save", unexpected_save)
    artifact = snapshot().model_copy(update={"run_id": surrogate})
    with pytest.raises(ValueError, match="invalid Unicode surrogate"):
        render_docx(artifact)


def test_save_failure_propagates_and_closes_partial_buffer(monkeypatch):
    streams = []

    def broken_save(self, output):
        streams.append(output)
        output.write(b"partial package")
        raise OSError("synthetic serialization failure")

    monkeypatch.setattr(WordDocument, "save", broken_save)
    with pytest.raises(OSError, match="synthetic serialization failure"):
        render_docx(snapshot())
    (stream,) = streams
    assert stream.closed


@pytest.mark.parametrize("document_type", ["hoa_don", "don_de_nghi"])
def test_legacy_reports_preserve_every_value_metadata_and_input(document_type):
    from docintel.domain.documents import DEFINITIONS
    from docintel.exporting.text import encode_text

    artifact = snapshot(document_type)
    before = artifact.model_dump_json()
    report = read_report(artifact)
    assert len(report.tables) == 2
    data = artifact.data.model_dump()
    assert rows(report.tables[0])[1:] == [
        (f.label, encode_text(str(data[f.field_id]))) for f in DEFINITIONS[document_type]
    ]
    assert [value for _, value in rows(report.tables[1])[1:]] == [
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
    assert not any("Hàng hóa" == p.text or "Quy ước:" in p.text for p in report.paragraphs)
    assert artifact.model_dump_json() == before
