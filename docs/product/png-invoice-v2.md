# PNG report mapping — EX-08 / #136

Owner authorized implementation. Expanded invoice v2 mapping is proposed to the
leader on #136; this document does not establish scope confirmation or review.
Use the same persisted `ProductExportArtifact` as JSON/XLSX/DOCX, with no source
image, prediction lookup, normalization, calculation, sorting or deduplication.

## Content order

1. Report title: `Báo cáo hóa đơn` or `Báo cáo đơn đề nghị`.
2. Invoice v1's five fields or application's seven fields in `DEFINITIONS` order.
3. For invoice v2, continue with all 16 `InvoiceDetails` header fields in schema
   order, using the [DOCX labels](docx-invoice-v2.md#mapping). Thus 21 headers.
4. V2 `Hàng hóa`: each persisted item has a vertical label/value block, identified
   by persisted position and actual `line_no`. Export all eight `Item` fields in
   schema order: line_no/product_code/product_name/unit/quantity/unit_price/
   discount_amount/line_amount. Duplicate codes and nonsequential line numbers
   stay unchanged. Empty items get an explanatory paragraph, no invented item.
5. `Thông tin xuất`: document_type, schema_version, document_id, run_id, revision,
   review_status, exported_at (ISO), provenance.data_origin,
   provenance.prediction_source. All nine values come from that same artifact.

Money/IDs/decimal strings are rendered as exact text, never float/scientific
notation or derived totals. Optional null adds ` (chưa có giá trị)` to the fixed
label; empty string adds ` (chuỗi rỗng)`, both with blank value. Zero prints `0`;
literal text `null` retains its ordinary label. Required legacy fields reject null.
Mapping guards fail if domain/data keys gain fields without an explicit mapping.

## Fixed layout and resource budget

RGB white background, black text, width1600px; padding64, content width1472.
Title48px bold; labels/section headings32px bold; values32px regular;
metadata24px regular. Gap24px between groups; line advance is at least 1.25×
font size and includes actual ascent/descent/ink bounds. No tiny eight-column grid.

Encoding E is applied once before measurement/drawing, including controls,
literal escapes/backslashes. Newlines are represented by E's literal escape,
not silently removed. Wrap at whitespace where possible; long tokens split only
between grapheme clusters or complete encoding tokens, preserving every character.
Measure using bundled Noto Sans metrics; validate ink and advance widths.

Measure → layout → check H and pixel budget → allocate1600×H → draw → encode
PNG bytes. H=10000 is valid; H>10000 or pixels>16000000 returns422
`EXPORT_TOO_LARGE`, `Nội dung quá dài để xuất PNG. Hãy chọn Word hoặc Excel.`
Stop measurement once the outcome is definitively overflow; do not allocate an
oversized raster, truncate, shrink, crop or split into several files.

Use pinned official Noto Sans Regular/Bold resources, OFL license, hashes and
glyph coverage derived from those exact bytes. Runtime has no network or OS-font
lookup. Missing/corrupt/hash mismatch/unsupported glyph fails before image
allocation and returns the existing safe500 envelope, not tofu or fallback.
Combining marks and Vietnamese must be supported; unsupported scripts/emoji
may require Word/Excel. No alternative character encoding is invented for glyphs.

## API and verification

`GET /api/v1/documents/{id}/export/png?run_id=...&revision=...` extends the binary
route; `image/png`, attachment `document-{id}-r{revision}.png`, no-store/nosniff/
request ID. Shared owner/session/latest/run/revision/confirmed/validation guards.
Snapshot → complete PNG encoding → receipt format png commit → attachment.
No open snapshot DB transaction while measuring/drawing; lost ACK may retain a
valid receipt even when the HTTP request fails. No JSON/DB schema changes.

Tests compare mapping/layout/draw inputs against persisted artifacts; decoding
PNG checks dimensions/integrity, not textual correctness. Native real HTTP/SQLite
samples require visual inspection of every successful image including bottom
metadata, item order and final sentinel, with hashes/fonts/software/source IDs.
Missing evidence stays PENDING. No frontend PNG selector until #137; this task
does not authorize merge or the start of #137/#138.
