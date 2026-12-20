"""Measure bundled Noto Sans and paginate encoded text before creating Office shapes."""

import math
from dataclasses import dataclass

from docintel.domain.documents import ProductExportArtifact
from docintel.exporting.png_fonts import FontFace, load_fonts
from docintel.exporting.png_text import measure_text, wrap_text
from docintel.exporting.pptx_content import report_sections
from docintel.exporting.text import encode_text

# Points. Measurement uses four pixels/point to retain fractional font advances.
SLIDE_WIDTH, SLIDE_HEIGHT = 960, 540
LEFT, WIDTH, LABEL_WIDTH = 36, 888, 280
BODY_TOP = 132
CELL_X, CELL_Y = 8, 3
SCALE = 4


@dataclass(frozen=True)
class Row:
    key: str
    label: tuple[str, ...]
    value: tuple[str, ...]
    height: int
    fragment: int


@dataclass(frozen=True)
class Page:
    section: str
    heading: str
    rows: tuple[Row, ...]
    metadata: bool
    notice: tuple[str, ...] = ()


@dataclass(frozen=True)
class Plan:
    title: str
    pages: tuple[Page, ...]
    footer: tuple[str, ...]
    footer_top: int
    body_height: int
    line_heights: dict[str, int]


def report_fonts() -> dict[str, FontFace]:
    bundled = load_fonts()
    result = {}
    for role, base, size in (
        ("title", "title", 28),
        ("label", "label", 20),
        ("value", "value", 20),
        ("metadata", "metadata", 14),
        ("metadata_label", "label", 14),
    ):
        source = bundled[base]
        result[role] = FontFace(
            source.font.font_variant(size=size * SCALE), size * SCALE, source.coverage
        )
    return result


def _wrap(text: str, face: FontFace, width: int) -> tuple[str, ...]:
    # Measured width has 8% reserve for Office text-engine differences. No shrink/auto-fit.
    return tuple(wrap_text(text, face, math.floor(width * SCALE * 0.92)))


def plan_report(artifact: ProductExportArtifact, fonts: dict[str, FontFace]) -> Plan:
    heights = {
        role: math.ceil(measure_text("", face).line_height / SCALE + 2)
        for role, face in fonts.items()
    }
    footer = _wrap(
        encode_text(f"{artifact.document_id} / r{artifact.revision}"),
        fonts["metadata"],
        WIDTH - 116,
    )
    footer_top = SLIDE_HEIGHT - 36 - len(footer) * heights["metadata"]
    body_height = footer_top - 20 - BODY_TOP
    title = encode_text(
        "Báo cáo hóa đơn" if artifact.document_type == "hoa_don" else "Báo cáo đơn đề nghị"
    )
    if len(_wrap(title, fonts["title"], WIDTH)) != 1 or heights["title"] > 44:
        raise ValueError("PPTX title cannot fit the fixed title area")
    pages = []
    for section in report_sections(artifact):
        metadata = section.key == "metadata"
        face = fonts["metadata" if metadata else "value"]
        label_face = fonts["metadata_label" if metadata else "label"]
        line_height = heights["metadata" if metadata else "value"]
        current, used, page_index = [], 0, 0

        def finish(section=section, metadata=metadata):
            nonlocal current, used, page_index
            heading = encode_text(section.title + (" (tiếp)" if page_index else ""))
            if len(_wrap(heading, fonts["label"], WIDTH)) != 1:
                raise ValueError("PPTX section heading cannot fit")
            pages.append(Page(section.key, heading, tuple(current), metadata))
            current, used, page_index = [], 0, page_index + 1

        if section.notice:
            notice = _wrap(encode_text(section.notice), face, WIDTH - 2 * CELL_X)
            if len(notice) * line_height > body_height:
                raise ValueError("PPTX empty-items notice cannot fit")
            pages.append(Page(section.key, encode_text(section.title), (), metadata, notice))
            continue
        for field in section.fields:
            label = _wrap(encode_text(field.label), label_face, LABEL_WIDTH - 2 * CELL_X)
            value = _wrap(encode_text(field.value), face, WIDTH - LABEL_WIDTH - 2 * CELL_X)
            full_height = max(len(label), len(value)) * line_height + 2 * CELL_Y
            if current and used + full_height > body_height:
                finish()
            remaining, fragment = value, 0
            while remaining:
                caption = _wrap(
                    encode_text(field.label + (" (tiếp)" if fragment else "")),
                    label_face,
                    LABEL_WIDTH - 2 * CELL_X,
                )
                capacity = (body_height - used - 2 * CELL_Y) // line_height
                if len(caption) > capacity or capacity < 1:
                    raise ValueError("PPTX field label cannot fit with a value line")
                chunk, remaining = remaining[:capacity], remaining[capacity:]
                height = max(len(caption), len(chunk)) * line_height + 2 * CELL_Y
                current.append(Row(field.key, caption, chunk, height, fragment))
                used += height
                fragment += 1
                if remaining:
                    finish()
            if used > body_height:
                raise ValueError("PPTX rows exceed the content area")
        if current:
            finish()
    number = f"{len(pages)}/{len(pages)}"
    if measure_text(number, fonts["metadata"]).width / SCALE > 100:
        raise ValueError("PPTX page number cannot fit the footer")
    return Plan(title, tuple(pages), footer, footer_top, body_height, heights)
