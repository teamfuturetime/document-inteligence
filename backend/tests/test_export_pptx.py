"""Read actual Office packages independently of the layout's internal row inventory."""

from io import BytesIO
from zipfile import ZipFile

import pytest
import regex
from pptx import Presentation
from pptx.enum.shapes import MSO_SHAPE_TYPE
from pptx.enum.text import MSO_AUTO_SIZE
from pptx.util import Pt
from test_export_docx import snapshot
from test_export_docx_v2 import expected
from test_export_xlsx_v2 import snapshot_v2

from docintel.domain.documents import DEFINITIONS
from docintel.exporting.docx import INVOICE_HEADERS, ITEM_FIELDS
from docintel.exporting.pptx import render_pptx
from docintel.exporting.pptx_content import report_sections
from docintel.exporting.pptx_layout import report_fonts
from docintel.exporting.text import encode_text


def read_sections(payload):
    """Only explicit soft breaks are layout; source controls were encoded beforehand."""
    sections = {}
    presentation = Presentation(BytesIO(payload))
    for slide in presentation.slides:
        key = next(
            shape.name.removeprefix("section:")
            for shape in slide.shapes
            if shape.name.startswith("section:")
        )
        rows = sections.setdefault(key, [])
        for shape in slide.shapes:
            if not shape.has_table:
                continue
            for row in shape.table.rows:
                label, value = (cell.text.replace("\v", "") for cell in row.cells)
                if label.endswith(" (tiếp)"):
                    assert rows[-1][0] == label.removesuffix(" (tiếp)")
                    rows[-1][1] += value
                else:
                    rows.append([label, value])
    return {key: [tuple(row) for row in rows] for key, rows in sections.items()}


@pytest.mark.parametrize("kind", ["hoa_don", "don_de_nghi", "v2", "empty"])
def test_readback_all_fields_metadata_order_and_editable_shapes(kind):
    artifact = (
        snapshot_v2(items=[])
        if kind == "empty"
        else snapshot_v2()
        if kind == "v2"
        else snapshot(kind)
    )
    before = artifact.model_dump_json()
    payload = render_pptx(artifact)
    report = Presentation(BytesIO(payload))
    content = read_sections(payload)
    assert (report.slide_width, report.slide_height) == (12192000, 6858000)
    assert next(iter(content)) == "metadata"
    assert content["metadata"] == [
        ("Loại tài liệu", artifact.document_type),
        ("Phiên bản dữ liệu", artifact.schema_version),
        ("Mã tài liệu", artifact.document_id),
        ("Mã lần xử lý", artifact.run_id),
        ("Bản sửa đổi", str(artifact.revision)),
        ("Trạng thái review", "confirmed"),
        ("Thời điểm xuất", artifact.exported_at.isoformat()),
        ("Nguồn dữ liệu", artifact.provenance.data_origin),
        ("Nguồn dự đoán", artifact.provenance.prediction_source),
    ]
    mapping = tuple((f.field_id, f.label) for f in DEFINITIONS[artifact.document_type])
    if artifact.schema_version == "2.0.0":
        mapping += INVOICE_HEADERS
    assert content["data"] == expected(mapping, artifact.data.model_dump())
    for index, item in enumerate(getattr(artifact.data, "items", []), 1):
        assert content[f"item:{index}"] == expected(ITEM_FIELDS, item.model_dump())
    for index, slide in enumerate(report.slides, 1):
        for shape in slide.shapes:
            assert shape.shape_type in (MSO_SHAPE_TYPE.TEXT_BOX, MSO_SHAPE_TYPE.TABLE)
            assert 0 <= shape.left < shape.left + shape.width <= report.slide_width
            assert 0 <= shape.top < shape.top + shape.height <= report.slide_height
            frames = (
                [cell.text_frame for row in shape.table.rows for cell in row.cells]
                if shape.has_table
                else [shape.text_frame]
            )
            for frame in frames:
                assert frame.auto_size == MSO_AUTO_SIZE.NONE
                assert not frame.word_wrap
                assert all(run.font.name == "Noto Sans" for p in frame.paragraphs for run in p.runs)
        assert (
            next(s.text for s in slide.shapes if s.name == "slide-number")
            == f"{index}/{len(report.slides)}"
        )
    with ZipFile(BytesIO(payload)) as package:
        assert package.testzip() is None
        assert not any(name.startswith(("ppt/media/", "ppt/fonts/")) for name in package.namelist())
        assert not any(
            b'TargetMode="External"' in package.read(name)
            for name in package.namelist()
            if name.endswith(".rels")
        )
    if kind == "empty":
        assert not any(key.startswith("item:") for key in content)
        assert any(
            "Không có dòng hàng" in s.text
            for slide in report.slides
            for s in slide.shapes
            if s.has_text_frame
        )
    assert artifact.model_dump_json() == before


@pytest.mark.parametrize("value", [None, "", "0", "null", "0000", "=1+1", "<XML> & Ánh"])
def test_optional_states_and_literal_values(value):
    artifact = snapshot_v2(buyer_name=value)
    assert (
        expected((("buyer_name", "Tên bên mua"),), {"buyer_name": value})[0]
        in read_sections(render_pptx(artifact))["data"]
    )


def test_order_duplicates_exact_numbers_and_review_null_are_not_recalculated():
    item = snapshot_v2().data.items[0].model_dump()
    artifact = snapshot_v2(
        total_amount=9007199254740991,
        buyer_name=None,
        subtotal=None,
        items=[
            dict(
                item,
                line_no=n,
                product_code="000DUP",
                quantity="0001.25000000",
                unit_price=9007199254740991,
                discount_amount=0,
                line_amount=None,
            )
            for n in (9, 2, 7)
        ],
    )
    sections = read_sections(render_pptx(artifact))
    assert list(sections) == ["metadata", "data", "item:1", "item:2", "item:3"]
    assert ("Tổng thanh toán", "9007199254740991") in sections["data"]
    assert ("Tổng tiền hàng (chưa có giá trị)", "") in sections["data"]
    for pos, n in enumerate((9, 2, 7), 1):
        assert sections[f"item:{pos}"] == expected(
            ITEM_FIELDS, artifact.data.items[pos - 1].model_dump()
        )
        assert sections[f"item:{pos}"][0] == ("STT", str(n))


@pytest.mark.parametrize(
    "text", ["W" * 16000 + "CUỐI", "Đề nghị tiếng Việt <&> \\ \x01 e\u0301 " * 250 + "HẾT"]
)
def test_long_field_fragments_roundtrip_without_splitting_unicode_or_escape_units(text):
    artifact = snapshot_v2(seller_address=text)
    payload = render_pptx(artifact)
    assert ("Địa chỉ bên bán", encode_text(text)) in read_sections(payload)["data"]
    report = Presentation(BytesIO(payload))
    fragments = []
    for slide in report.slides:
        for shape in slide.shapes:
            if shape.has_table:
                for row in shape.table.rows:
                    label = row.cells[0].text.replace("\v", "")
                    if label.startswith("Địa chỉ bên bán"):
                        fragments.extend(row.cells[1].text.split("\v"))
                        assert all(
                            r.font.size == Pt(20)
                            for p in row.cells[1].text_frame.paragraphs
                            for r in p.runs
                        )
    boundaries = set()
    total = 0
    for unit in regex.findall(r"\\\\|\\u[0-9A-F]{4}|\X", encode_text(text)):
        total += len(unit)
        boundaries.add(total)
    total = 0
    for fragment in fragments:
        total += len(fragment)
        assert total in boundaries
    assert len(report.slides) > 3


def test_long_metadata_continues_before_data_and_footer_does_not_overflow():
    artifact = snapshot().model_copy(update={"document_id": "W" * 128, "run_id": "W" * 128})
    content = read_sections(render_pptx(artifact))
    assert ("Mã tài liệu", "W" * 128) in content["metadata"]
    assert ("Mã lần xử lý", "W" * 128) in content["metadata"]
    assert list(content)[:2] == ["metadata", "data"]


def test_short_item_with_null_amount_keeps_all_eight_fields_on_one_slide():
    item = snapshot_v2().data.items[0].model_dump()
    artifact = snapshot_v2(items=[dict(item, line_amount=None)])
    payload = render_pptx(artifact)
    report = Presentation(BytesIO(payload))
    slides = [
        slide
        for slide in report.slides
        if any(shape.name == "section:item:1" for shape in slide.shapes)
    ]
    assert len(slides) == 1
    assert read_sections(payload)["item:1"] == expected(
        ITEM_FIELDS, artifact.data.items[0].model_dump()
    )


def test_schema_drift_missing_font_or_glyph_fails_before_serialization(monkeypatch):
    import docintel.exporting.pptx as renderer
    import docintel.exporting.pptx_content as mapping
    from docintel.exporting.png_fonts import PngFontError

    monkeypatch.setattr(mapping, "INVOICE_HEADERS", ())
    with pytest.raises(ValueError, match="mapping"):
        report_sections(snapshot_v2())
    with pytest.raises(PngFontError, match="glyph"):
        render_pptx(snapshot(seller_name="Mẫu 😀"))
    monkeypatch.setattr(renderer, "report_fonts", lambda: (_ for _ in ()).throw(OSError("missing")))
    with pytest.raises(OSError):
        render_pptx(snapshot())


def test_failed_save_closes_serialization_buffer(monkeypatch):
    from pptx.presentation import Presentation as PresentationType

    buffers = []

    def fail(self, target):
        buffers.append(target)
        target.write(b"partial")
        raise OSError("serialization failed")

    monkeypatch.setattr(PresentationType, "save", fail)
    with pytest.raises(OSError):
        render_pptx(snapshot())
    assert buffers[0].closed


def test_fonts_use_the_same_bundled_faces_for_measurement():
    fonts = report_fonts()
    assert fonts["value"].font.getname() == ("Noto Sans", "Regular")
    assert fonts["label"].font.getname() == ("Noto Sans", "Bold")
    assert fonts["value"].size == 80
