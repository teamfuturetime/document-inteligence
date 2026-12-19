# DOCX invoice v2

EX-06 / #134 extends the existing editable A4 report to the persisted invoice v2
artifact. Owner authorized implementation; expanded acceptance still requires
leader confirmation and reviewer approval before merge. No frontend selector is
part of this change (#135).

## Mapping

V1 invoice and application retain their existing five/seven field tables. V2
starts with these five invoice fields, in order: `invoice_number`, `invoice_date`,
`seller_name`, `total_amount`, `currency`. The same table continues with:

| Key | Label |
| --- | --- |
| invoice_time | Giờ (HH:mm) |
| seller_address | Địa chỉ bên bán |
| seller_tax_id | MST bên bán |
| seller_phone | Số điện thoại |
| buyer_name | Tên bên mua |
| buyer_address | Địa chỉ bên mua |
| buyer_tax_id | MST bên mua |
| subtotal | Tổng tiền hàng |
| discount_amount | Giảm giá toàn đơn |
| tax_rate | Thuế suất (%) |
| tax_amount | Tiền thuế |
| tax_included | Giá đã gồm thuế |
| service_fee | Phí dịch vụ |
| payment_method | Thanh toán bằng |
| cash_received | Tiền khách đưa |
| change_amount | Tiền thừa |

Each persisted item has its own two-column label/value table, in persisted order.
The eight fields are `line_no` (STT), `product_code` (Mã hàng), `product_name`
(Tên hàng), `unit` (Đơn vị), `quantity` (Số lượng), `unit_price` (Đơn giá),
`discount_amount` (Giảm giá), `line_amount` (Thành tiền). A heading identifies
persisted position and actual `line_no`; position never replaces that value.
Duplicate codes, nonsequential line numbers and an empty list remain unchanged.
An empty list gets an explanatory paragraph, never an invented row.

The final metadata table has nine entries from the same artifact:
`document_type`, `schema_version`, `document_id`, `run_id`, `revision`,
`review_status`, `exported_at` (ISO text), `provenance.data_origin`,
`provenance.prediction_source`. No monetary metadata is calculated; all money is
already exact text, including integers above Excel's 15-digit precision.

## Value and layout contract

Optional null appends ` (chưa có giá trị)` to the fixed field label and leaves the
value blank. Empty string appends ` (chuỗi rỗng)` with a blank value. Zero is `0`;
literal text `null` is ordinary text with no state suffix. The legend explains
this convention. Required v1 fields still reject null. IDs and decimal strings
retain all leading/trailing zeros. No prediction fallback, arithmetic, sorting,
merging, truncation or Excel cell limit applies.

All values use encoding E from the export specification, once. Inserted U+200B
wrap opportunities use the `Export Soft Break` character style so machine
readback can remove only renderer-added breaks. Long fields continue in bounded
fragments, each with its label. Table headers repeat; no fixed row height or
eight-column miniature grid. A4 portrait, 20 mm margins, 50/120 mm columns,
11 pt body. Tables and text remain editable, not images. No data-supplied links,
fields, macros, source images or embedded objects are created.

Noto Sans regular/bold must be installed for matching pagination. Fonts are
requested, not embedded. Word/LibreOffice can substitute installed fonts
(for example Arial or Liberation Sans); substituted pagination needs separate
visual verification. Runtime reports must name the actual application/fonts.

## Acceptance evidence

Roundtrip must compare all 21 headers, eight fields per item, persisted order and
nine metadata values to the source artifact; schema mapping guards must fail on
unmapped fields. Cover null/empty/zero, IDs, decimal text, large money, Unicode,
XML/control encoding, long fields, serialization and package relationships.
HTTP/native evidence must download v1/v2/application, read back persisted JSON,
render all pages of short/long/many-item samples, check end sentinels and record
sample IDs, application/font versions, hashes and source SHA. Synthetic only;
personal runtime files stay outside Git. Missing visual evidence is PENDING.

API uses the shared accepted snapshot and receipt sequence specified in
[export-api.md](export-api.md); no DB or JSON artifact schema migration is needed.
