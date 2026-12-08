# Ca nghiệm thu synthetic cho export — EX-01

Đặc tả input → output của [#129](https://github.com/teamfuturetime/document-inteligence/issues/129),
theo [mapping/layout](../product/export-formats.md). Các ca dưới **chưa chạy renderer**;
JSON block là input thiết kế cho `ProductExportArtifact`, không file export đã tạo,
không OCR evidence/benchmark hay receipt người dùng đã tải file.
ID/timestamp và tên tổ chức/người hoàn toàn synthetic, không trỏ tới DB đang chạy.
`prediction_source=model` minh họa contract service hiện hành, không chứng minh inference.

## Hóa đơn: input chuẩn I-BASE

```json
{
  "document_type": "hoa_don",
  "schema_version": "1.0.0",
  "document_id": "00000000000000000000000000000129",
  "run_id": "00000000000000000000000000001129",
  "revision": 2,
  "data": {
    "invoice_number": "0000123",
    "invoice_date": "2026-12-09",
    "seller_name": "Công ty Mẫu Ánh Dương",
    "total_amount": 0,
    "currency": "VND"
  },
  "review_status": "confirmed",
  "provenance": {
    "data_origin": "synthetic",
    "prediction_source": "model"
  },
  "exported_at": "2026-12-09T02:00:00Z"
}
```

Mỗi case bắt đầu từ bản sao I-BASE; chỉ thay field được nêu. Mọi format vẫn giữ
5 nhãn/values theo DEFINITIONS và chín metadata trong artifact tương ứng.

| Case | Input / biến thể | Output mong đợi và cách kiểm khi triển khai |
| --- | --- | --- |
| I-01 | I-BASE | XLSX `Du lieu!A1:E1` = Số hóa đơn, Ngày hóa đơn, Đơn vị bán hàng, Tổng thanh toán, Tiền tệ; A2=`0000123` text, B2=`2026-12-09` text, C2 đủ dấu, D2=0 numeric, E2=`VND` text. DOCX/PNG/PPTX hiển thị đủ 5 cặp, tiền `0`, không trống/false/null. JSON giữ data và integer 0. |
| I-02 | total_amount=999999999999999 | Numeric XLSX format `0`, exact metadata=`999999999999999`, precision=`exact_numeric`; ba báo cáo văn bản đủ 15 digits, không số mũ. Parse và mở Office kiểm giá trị. |
| I-03 | total_amount=9007199254740991 | Miền domain hợp lệ. XLSX D2 vẫn numeric; Thong tin có exact text `9007199254740991`, `use_exact_text` và cảnh báo/comment về precision; text exact tồn tại qua Office open/save. DOCX/PNG/PPTX và JSON đủ 16 digits. Không đòi numeric Excel giữ chính xác toàn bộ 16 digits. |
| I-04 | Lần lượt seller_name=`=1+1`, `+SUM(A1:A2)`, `-1+2`, `@SUM(A1:A2)` | Bốn lần xuất độc lập. XLSX C2 giữ literal, không type `f`/OOXML `<f>`/external link; không thêm apostrophe vào value. DOCX/PNG/PPTX hiển thị nguyên chuỗi, không evaluate. |
| I-05 | seller_name = `("Công ty Mẫu Ánh Dương " * 700) + "HẾT-HÓA-ĐƠN"` | 15411 code points, NFC/whitespace hợp lệ. XLSX C2 lưu đủ; DOCX chia trang, PPTX chia slide và còn sentinel cuối. PNG đo thật: trả đầy đủ nếu <=10000 px, nếu vượt trả 422 EXPORT_TOO_LARGE; không crop để làm ca xanh. |
| I-06 | total_amount=-1 hoặc 9007199254740992; invoice_date=`2026-02-30`; currency=`USD`; invoice_number=null | Mỗi biến thể riêng không thể thành confirmed artifact hợp lệ; kiểm draft/final validators và route guards. Không render hoặc ghi event exported. Không sửa expected để cho phép export dữ liệu sai. |
| I-07 | Raw review seller_name=`  Công ty\nMẫu\tÁnh Dương  ` | Sau save/confirm, persisted value=`Công ty Mẫu Ánh Dương`; bốn renderer dùng đúng chuỗi này. Layout có thể wrap nhưng không tái tạo newline từ raw input. |
| I-08 | seller_name chứa ký tự XML không hợp lệ U+0001 và một literal `\u0001` | Khi domain cho phép input này, Office hiển thị escape reversible theo spec, phân biệt control thật/literal backslash; không mất ký tự hoặc tạo XML lỗi. PNG hiển thị cùng escape cho control không có glyph; thiếu glyph/font phải lỗi an toàn, không success event. |

Các công thức sinh chuỗi ở bảng dùng phép lặp chuỗi Python, không phải giá trị literal
đưa vào file. Giữ expected text đầy đủ trong test tương lai; sentinel kiểm phần cuối,
không thay so sánh toàn bộ chuỗi. Mốc EX-01 chỉ kiểm tính hợp lệ input, mapping và
expectations; roundtrip/visual/native thuộc các issue renderer và #140.

## Đơn đề nghị: input chuẩn A-BASE

```json
{
  "document_type": "don_de_nghi",
  "schema_version": "1.0.0",
  "document_id": "00000000000000000000000000000229",
  "run_id": "00000000000000000000000000001229",
  "revision": 3,
  "data": {
    "full_name": "Nguyễn Mẫu Ánh",
    "student_id": "0000123456",
    "date_of_birth": "2005-02-28",
    "class_name": "SE-MẪU-01",
    "faculty": "Công nghệ thông tin mẫu",
    "request_content": "Đề nghị cấp bản xác nhận phục vụ bài tập dữ liệu tổng hợp.",
    "request_date": "2026-12-09"
  },
  "review_status": "confirmed",
  "provenance": {
    "data_origin": "synthetic",
    "prediction_source": "model"
  },
  "exported_at": "2026-12-09T02:00:00Z"
}
```

Mỗi case sao chép A-BASE. Expected order: Họ và tên, Mã sinh viên, Ngày sinh, Lớp,
Khoa, Nội dung đề nghị, Ngày làm đơn. XLSX có A1:G2; không tạo cột/sheet hóa đơn.

| Case | Input / biến thể | Output mong đợi và cách kiểm khi triển khai |
| --- | --- | --- |
| A-01 | A-BASE | B2=`0000123456` text, C2/G2 là ISO text, toàn bộ A2:G2 là string. DOCX A4 đủ 7 nhãn; PNG width1600 và không mất dấu; PPTX metadata trước data, 16:9. Mọi metadata khớp revision3/run/document của A-BASE. |
| A-02 | request_content=`("Đề nghị xác nhận dữ liệu mẫu. " * 500) + "HẾT-ĐƠN"` | Chuỗi dài NFC <=16000; XLSX F2 lưu đủ, DOCX nhiều trang, PPTX nhiều slide với nhãn tiếp và sentinel cuối. PNG đo đầy đủ, thành công hoặc EXPORT_TOO_LARGE theo chiều cao thực; không cắt text. |
| A-03 | request_content=`("M" * 15992) + " HẾT-ĐƠN"` | Đúng 16000 code points, không whitespace đầu/cuối. Token dài phải wrap, còn sentinel, không overflow DOCX/PPTX. XLSX giữ đủ 16000, không truncate; PNG báo lỗi nếu H>10000. |
| A-04 | request_content lần lượt `=1+1`, `+SUM(A1:A2)`, `-1+2`, `@SUM(A1:A2)` | XLSX F2 string, không formula/external relationship; ba báo cáo văn bản literal. Nội dung không được diễn giải như HTML/OOXML. |
| A-05 | full_name input Unicode NFD của `Nguyễn Mẫu Ánh`; raw request_content có newline/tab/nhiều spaces | Sau review save/confirm, NFC và whitespace theo domain. Renderer không phục hồi raw/newline; dấu tiếng Việt và persisted text khớp ở cả bốn format. |
| A-06 | student_id=123456 (integer), student_id=`00A123`, date_of_birth=`2026-02-30`, request_date=`2000-01-01`, request_content=null | Mỗi biến thể riêng thất bại final validation/confirm. Không tạo artifact hoặc success event. ID không được tự ép từ integer thành string. |
| A-07 | Bản persisted revision3 confirmed; UI có text request_content mới chưa lưu | Export revision3 lấy **nội dung cũ đã lưu**; dirty form không chui vào file. Nếu UI đã save tạo revision4 draft thì yêu cầu revision3 bị REVISION_CONFLICT; revision4 bị NOT_CONFIRMED. |
| A-08 | Prediction request_content khác null; review `is_reviewed=true, reviewed_value=null` | Effective value=null, confirm/export bị chặn validation/NOT_CONFIRMED theo trạng thái persisted. Không fallback prediction để tạo báo cáo có vẻ hợp lệ. |

## Biên layout và kiểm liên định dạng

| Case | Setup | Expected |
| --- | --- | --- |
| B-01 | Layout PNG được đo H=9999,10000,10001; width1600 cố định | Hai giá trị đầu hợp lệ, H=10001 → HTTP422 EXPORT_TOO_LARGE, không ảnh một phần/event. Test unit layout bổ sung ca input persisted thực đo vượt pixel budget. |
| B-02 | Thiếu regular/bold font, hash font sai hoặc encoder phát sinh lỗi | Không fallback font, không HTTP200 file lỗi hoặc exported event. ErrorEnvelope an toàn, không path/stack; lỗi font/renderer nội bộ dùng INTERNAL_ERROR. |
| B-03 | Chạy I-BASE và A-BASE qua JSON + bốn format từ cùng revision | 5/7 trường cùng giá trị và metadata ngoại trừ exported_at riêng từng request. Xử lý timestamp timezone nhất quán, không ép timestamp các lần xuất độc lập phải bằng nhau. |
| B-04 | Word/PowerPoint/LibreOffice mở các case Unicode và long token | Không warning sửa file, không thiếu glyph/clipping/overflow; đủ trang/slide và sentinel; kiểm mọi trang/slide, ghi phiên bản công cụ/font. |
| B-05 | Gửi dữ liệu synthetic dưới provenance.data_origin=`sample` trong một artifact mẫu được phép | Các file hiện `sample` đúng artifact; không tự đổi thành `synthetic`. Đây là kiểm metadata, không cho phép đưa dữ liệu người dùng thật vào repo. |

Các case I-01..I-08, A-01..A-08, B-01..B-05 là mã ca kiểm thử EX-01,
không phải requirement IDs mới hoặc bằng chứng đã nghiệm thu #140.

## Điều kiện ghi nhận kết quả

Mỗi ca thực chạy phải ghi source HEAD/dirty state, case ID/input hash, format,
tool/font versions, output hash/dimensions/pages/slides hoặc HTTP error và request ID.
Không tự điền PASS cho các ca thiết kế; kiểm parser không thay visual review.
Các ca session/owner/stale/null và render-failure phải chạy qua service/API persisted
trên SQLite thật khi triển khai, không chỉ dựng artifact trực tiếp bỏ qua guard.
Giữ final web/AI gates của #85 riêng, không lấy bộ ca synthetic này thay nghiệm thu đó.
