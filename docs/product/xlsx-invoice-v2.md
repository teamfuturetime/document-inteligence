# XLSX invoice v2 — mở rộng acceptance EX-04 / #132

Owner Thảo chốt phương án xuất đầy đủ invoice v2 trong phiên triển khai ngày
19/12/2026, sau khi #216 bổ sung schema 2.0.0. Đây là mở rộng acceptance của
[#132](https://github.com/teamfuturetime/document-inteligence/issues/132), không đổi
JSON schema, DB schema hoặc acceptance renderer khác. Nhóm trưởng được đề nghị
xác nhận phạm vi trên issue/Discussion; Quang phải re-review phạm vi mở rộng trên
HEAD mới trước merge. Không coi tài liệu này là approval của hai người đó.

## Workbook và mapping

Invoice v1 và đơn đề nghị giữ nguyên hai sheet `Du lieu`, `Thong tin` cùng layout,
kiểu ô và metadata đã có. Invoice v2 có ba sheet theo thứ tự `Du lieu`, `Thong tin`,
`Hang hoa`. Mọi giá trị chỉ lấy từ cùng `ProductExportArtifact` persisted confirmed;
không đọc prediction/review riêng, không fallback, normalize, tính lại hoặc truncate.

`Du lieu`: dòng 1 là nhãn; dòng 2 là giá trị. Năm cột đầu giữ mapping hóa đơn v1,
sau đó là toàn bộ header mở rộng của `InvoiceDetails` theo thứ tự dưới đây.

| Cột | Persisted path | Nhãn | Kiểu ô khi không null |
| --- | --- | --- | --- |
| A | data.invoice_number | Số hóa đơn | text |
| B | data.invoice_date | Ngày hóa đơn | ISO text |
| C | data.seller_name | Đơn vị bán hàng | text |
| D | data.total_amount | Tổng thanh toán | integer numeric + exact metadata |
| E | data.currency | Tiền tệ | text |
| F | data.invoice_time | Giờ (HH:mm) | text |
| G | data.seller_address | Địa chỉ bên bán | text |
| H | data.seller_tax_id | MST bên bán | text |
| I | data.seller_phone | Số điện thoại | text |
| J | data.buyer_name | Tên bên mua | text |
| K | data.buyer_address | Địa chỉ bên mua | text |
| L | data.buyer_tax_id | MST bên mua | text |
| M | data.subtotal | Tổng tiền hàng | integer numeric + exact metadata |
| N | data.discount_amount | Giảm giá toàn đơn | integer numeric + exact metadata |
| O | data.tax_rate | Thuế suất (%) | exact decimal text |
| P | data.tax_amount | Tiền thuế | integer numeric + exact metadata |
| Q | data.tax_included | Giá đã gồm thuế | literal yes/no text |
| R | data.service_fee | Phí dịch vụ | integer numeric + exact metadata |
| S | data.payment_method | Thanh toán bằng | text |
| T | data.cash_received | Tiền khách đưa | integer numeric + exact metadata |
| U | data.change_amount | Tiền thừa | integer numeric + exact metadata |

`Hang hoa`: dòng 1 là nhãn; mỗi phần tử `data.items[i]` là một dòng ở Excel `i+2`,
giữ nguyên thứ tự persisted và giá trị `line_no`. Không sort, deduplicate hoặc
đánh lại số; mã hàng trùng nhau vẫn là các dòng riêng. Danh sách rỗng vẫn có sheet
với đủ tám header, không tự thêm dòng dữ liệu.

| Cột | Persisted item key | Nhãn | Kiểu ô khi không null |
| --- | --- | --- | --- |
| A | line_no | STT | integer numeric |
| B | product_code | Mã hàng | text, giữ số 0 đầu |
| C | product_name | Tên hàng | text |
| D | unit | Đơn vị | text |
| E | quantity | Số lượng | exact decimal text |
| F | unit_price | Đơn giá | integer numeric + exact metadata |
| G | discount_amount | Giảm giá | integer numeric + exact metadata |
| H | line_amount | Thành tiền | integer numeric + exact metadata |

Freeze dòng header ở `A2`; các cột wrap text. Không truncate dữ liệu dài để vừa bố
cục. Chuỗi decimal giữ nguyên dạng persisted, gồm số 0 đầu và trailing zeros;
không chuyển qua float/Decimal để serialize thành số Excel.

## Null và precision

Null là ô trống, khác số 0, không thay bằng chuỗi `"null"` hoặc prediction. `Thong tin`
ghi `xlsx.null.<persisted path>` = text `true` cho mỗi null, ví dụ
`xlsx.null.data.items[0].product_code`. Chuỗi rỗng được ghi riêng bằng
`xlsx.empty_text.<persisted path>` = text `true`, để phân biệt sau khi Excel mở/lưu
ô rỗng. Path item dùng index zero-based của mảng persisted, không dùng mã hàng.

Mỗi số tiền không null trong header/items có `<persisted path>_exact` là chuỗi số
nguyên đầy đủ, và `xlsx.precision.<persisted path>` là `exact_numeric` nếu không
quá 999999999999999, ngược lại `use_exact_text`. Ví dụ
`data.items[0].unit_price_exact`. Ô numeric vượt biên 15 chữ số có comment nêu
đúng key exact và hướng lấy JSON. Không hứa Excel giữ nguyên 16 chữ số sau save.
Metadata `data.total_amount_exact`, `xlsx.amount_precision` và warning cũ giữ nguyên.

## Safety, API và receipt

Encoding E, literal formula-like text và literal OOXML `_xHHHH_` áp dụng cho mọi
chuỗi, gồm header, items, metadata và comment. Không formula/hyperlink/external
relationship/macro từ nội dung. Giới hạn ô tính sau encoding bằng UTF-16 code units:
32767 được chấp nhận, vượt biên trả `422 EXPORT_TOO_LARGE` cùng safe ErrorEnvelope
và request ID. JSON cùng run/revision vẫn chứa toàn bộ dữ liệu, không áp dụng E.

Giữ thứ tự snapshot → render/encode đủ workbook → commit receipt → attachment.
Overflow ở bất kỳ header/item/metadata nào không có attachment hay successful
receipt. Lỗi renderer/encode/persistence ngoài dự kiến vẫn HTTP 500. Owner/session,
latest/run/revision/confirmed/validation gates và receipt format `xlsx` giữ nguyên.
App 0.8.0 hợp nhất API XLSX và invoice v2 từ main; generated contracts/types/examples
được sinh từ backend, không sửa tay. JSON schema 1.0.0/2.0.0 và SQLite schema 2 giữ nguyên.

## Kiểm chứng bắt buộc

Roundtrip v1/application không đổi; invoice v2 đủ 21 header và 8 item columns,
nhiều dòng/trùng mã/thứ tự/line_no, bảng rỗng, reviewed null, zero, ID0, Unicode,
decimal cực trị và trailing zeros; tiền ở biên 15/16 chữ số, exact/null metadata.
Kiểm chuỗi dài/formula/control/OOXML, overflow ở header và items không receipt và
JSON cùng snapshot vẫn đầy đủ; session/owner/stale/concurrent save/reprocess và
persistence failure. Mở/lưu/mở lại workbook v1/v2 bằng Excel thực tế và đối chiếu
các giá trị exact bằng metadata. Evidence phải ghi rõ bản phần mềm và SHA.
