# XLSX v1/v2 — Excel roundtrip 19/12/2026

Thảo, có Codex hỗ trợ, theo mở rộng acceptance #132 do owner chốt trong phiên
triển khai. [Mapping](../product/xlsx-invoice-v2.md), [PR193](https://github.com/teamfuturetime/document-inteligence/pull/193),
[yêu cầu xác nhận phạm vi](https://github.com/teamfuturetime/document-inteligence/issues/132#issuecomment-7868021735).
Chưa thay approval của reviewer hoặc xác nhận của nhóm trưởng.

## Source và phương pháp

Code SHA `82845430a36ab2b6345751be6327703e21d62e61` (renderer/API/tests hoàn chỉnh),
app 0.8.0, openpyxl 3.1.5, Python 3.14.5/uv 0.12.22. Invoice v1 và application
được dựng từ artifact synthetic. V2-long gồm ba item persisted theo thứ tự line_no
9,3,2, mã hàng trùng, text khoảng16000 ký tự có sentinel, literal formula/OOXML,
null/empty, decimal `1234567890123456.12345678`, `0001.50000000`, tiền0 và
9007199254740991. V2-http là response XLSX từ FastAPI TestClient/SQLite sau review
null và confirm, Google transport synthetic; không gọi API ngoài.

Excel **16.0 build17932** qua COM ẩn mở từng workbook, kiểm từng cell/comment và
sheet order, lưu thành file mới rồi đóng/mở lại và lặp kiểm tra. Tổng390 vị trí ô
trong bốn workbook được kiểm cả hai lượt. Không có formula/hyperlink trong các ô
đã kiểm. Chuỗi, ID0, decimal và exact/null metadata so sánh ordinal đầy đủ; numeric
trong biên15 chữ số so sánh chính xác. Numeric trên15 chữ số cho phép sai khác tối
đa1 do Excel; exact text metadata và comment chỉ đúng key vẫn phải nguyên vẹn.
Không coi giá trị numeric gần đúng là tiền exact, không dùng workbook để tính lại.

Đây là mở/lưu/mở lại bằng Excel thực tế và đối chiếu tự động, không phải human
visual QA hoặc bằng chứng render/in ấn mọi bố cục. Binary/expected/evidence runtime
không commit, không chứa dữ liệu thật, DB, credentials hoặc OCR output riêng tư.

## Kết quả PASS

| Case | Cells | SHA256 workbook trước Excel | SHA256 sau Excel save |
| --- | --- | --- | --- |
| invoice-v1 | 36 | `0d327eb40d3374b7de3a1d61d361e53125336ecf90c2f52bf9d9c0a800762969` | `2dafb257f14adae103eb93acd8cfefdebe24de4fe0ba662524d364d68c8bb699` |
| application-v1 | 34 | `b0d6585fb0a19e2a6ffe8d1e995735f29641dd67ab2fe383eb433ddc185a076c` | `b4753f479031da34160a7c5fddbbf41cdcd2d3a2dd7a7f1f7d38414e7dbdd628` |
| invoice-v2-long | 170 | `7eabd7e369b8c880c98d70cebec615ab14b1d08a956d384caa505becdc1be1e0` | `c906fd407bc8770a2191a3c0cd916fa6b1b0be6fc147e8337c0a328565dc62b5` |
| invoice-v2-http | 150 | `b5c31ecd309d14e55faf72ca276204ba9e69a689160da369ab5523c6af3017b8` | `f1d72e9242cdd9aea41a5e635d21f41008137240c8bb926efc94917da48141df` |

Không so sánh hash ZIP trước/sau để khẳng định byte-identical: Excel tự serialize
lại container. Kiểm dữ liệu và exact metadata độc lập với hash, hash chỉ định danh
artifact thực sự mở/lưu. Workbook downloads được tạo theo request, không hứa hash
ổn định giữa hai lần export có exported_at/ZIP timestamp khác nhau.

## Regression tự động

- `test_export_xlsx_v2.py`:28 PASS, gồm mọi header/item mapping, empty table, monetary
  boundaries, full encoded text, literal/formula safety, UTF-16 32767/32768 và
  200 dòng dài không truncate.
- `test_export_xlsx_v2_api.py`:16 PASS trên local/session. Receipt chỉ sau bytes;
  overflow422 và failure trước commit không có successful receipt/attachment.
  Lost ACK sau commit giữ đúng một receipt dù response500, không hứa exactly-once.
  Concurrent edit tạo revision mới nhưng accepted workbook/receipt vẫn gắn revision cũ.
- V1 renderer31 PASS ở mốc header; focused API/snapshot/receipt/invoice merge55 PASS
  sau khi đổi temp ngoài Git. Hai lỗi fixture JSON datetime trong tests mới đã sửa
  bằng strict JSON reader trước commit. Lỗi temp setup ban đầu không tính pass.

Full required validation, CI đúng HEAD/base và quyết định merge được ghi trên PR193
sau khi hoàn tất; report này không suy kết quả của các checks đang chạy hoặc approval.
Không mở #133, đổi JSON schemas, DB hoặc bỏ invoice v2 của #216.
