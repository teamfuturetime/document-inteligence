# ADR0013 — Export đa định dạng từ confirmed snapshot

> Cập nhật tại `394096c2` · [Năm định dạng web](../product/export-runbook.md) đã tích hợp. Nghiệm thu #140 còn mở. Nội dung gốc bên dưới ghi bối cảnh lúc đề xuất.

Status: đặc tả EX-01 / [#129](https://github.com/teamfuturetime/document-inteligence/issues/129),
chờ PR review/tích hợp. Phạm vi được owner duyệt và ghi tại
[#128](https://github.com/teamfuturetime/document-inteligence/issues/128), nhận việc/assignee
của thao-181 đã có trên issue. Chưa phải approval của NhatquangPham hoặc xác nhận
các renderer đã triển khai. Nền khảo sát main `f10b35a`, kế thừa
[ADR0008](0008-primary-invoice-platform.md) và [ADR0011](0011-authentication-ownership.md).

## Context và phương án

Hiện backend xuất JSON từ revision persisted/confirmed/latest, frontend tải JSON.
Người dùng yêu cầu XLSX, DOCX, PNG, PPTX cho từng hóa đơn và đơn đề nghị bằng báo cáo
cố định. Dữ liệu đã review là nguồn chuẩn; ảnh/OCR không phải nguồn để tái dựng file.

| Phương án | Đánh giá |
| --- | --- |
| Renderer backend từ cùng ProductExportArtifact | Chọn: giữ owner/run/revision/validation ở một nơi, file nhất quán với confirmed snapshot |
| Frontend render dữ liệu form đang mở | Không chọn: có thể dùng dirty/stale values, khó giữ auth/null/provenance semantics |
| Port app/DB/export code từ nhánh cá nhân | Không chọn: nền/contract khác, thêm chi phí migration; chỉ khảo sát nền main hiện hành |
| Tái tạo ảnh gốc hoặc custom template/batch | Ngoài phạm vi đã giao; cần quyết định riêng |

## Quyết định

Mở rộng **PRODUCT_MVP** trên MVP-06, giữ MVP-04/MVP-05/DATA-01 và JSON hiện hành.
Không nâng các định dạng mới thành COURSE_REQUIRED hoặc thay rubric.
Áp dụng [mapping/layout bốn định dạng](../product/export-formats.md),
[HTTP/snapshot/event semantics](../product/export-api.md) và
[synthetic acceptance cases](../testing/export-acceptance.md).

- XLSX: hai sheet `Du lieu`/`Thong tin`, đúng 5/7 field DEFINITIONS, text/ID/ISO date
  an toàn và tiền numeric. Với miền tiền vượt precision Excel, metadata exact text
  và cảnh báo giữ giá trị lossless; không thu hẹp JSON domain hoặc làm tròn im lặng.
- DOCX: A4, bảng nhãn–giá trị + metadata, flow nhiều trang cho nội dung dài.
- PNG: RGB trắng rộng1600px, <=16000000 pixels, Noto Sans regular/bold có license/hash;
  preflight overflow trả 422 EXPORT_TOO_LARGE, hướng dẫn Word/Excel.
- PPTX: 16:9, metadata trước dữ liệu, chia slide/field fragments; không truncate/overflow.

Backend dùng chung bước snapshot: owner → latest run → succeeded/latest revision →
confirmed/validation/final domain. Render ngoài write transaction/event loop, không
đọc lại mutable latest data. Các request mới kiểm lại; snapshot đã chấp nhận giữ ID/
revision đã chụp dù có edit trong lúc render. Event exported ghi sau file tạo đủ bytes,
kèm format; nghĩa là tạo file thành công ở server, không chứng minh người dùng đã lưu.
Lost-ACK/network không có exactly-once guarantee; không rewrite lịch sử cũ.

Giữ endpoint JSON, thêm `/export/{format}` cho định dạng đã triển khai, query run_id/
revision bắt buộc, MIME/attachment/no-store/error envelope theo spec. App version,
OpenAPI/generator/generated/types/examples/tests phải đồng bộ **khi triển khai API**;
EX-01 chỉ viết tài liệu, không bump app/schema hoặc sinh route giả.
Không cần DB migration/persisted output cho thiết kế này; product/export schema1.0.0
giữ nguyên nếu cấu trúc không đổi. File tạo theo request và cleanup sau sử dụng.

Libraries dự kiến: openpyxl/python-docx/Pillow/python-pptx. Issue renderer chọn pin/lock
tương thích Python của repo, kiểm license và chỉ bundle font cần thiết với provenance.
EX-01 không thêm dependency/font binary, không tạo file export sản phẩm.

## Bàn giao và kiểm chứng

[#129](https://github.com/teamfuturetime/document-inteligence/issues/129) đặc tả →
[#130](https://github.com/teamfuturetime/document-inteligence/issues/130) snapshot/event chung,
[#131](https://github.com/teamfuturetime/document-inteligence/issues/131) helper download →
backend/web XLSX #132/#133, DOCX #134/#135, PNG #136/#137, PPTX #138/#139 →
[#140](https://github.com/teamfuturetime/document-inteligence/issues/140) nghiệm thu thật →
[#141](https://github.com/teamfuturetime/document-inteligence/issues/141) runbook.
Thứ tự/dependency chi tiết giữ theo #128, không bắt đầu issue tiếp theo trước điều kiện
đã chốt. Mỗi issue có PR riêng; request review không thay approval của reviewer.

EX-01 kiểm docs/links/requirements/field mapping và input synthetic bằng domain;
renderer roundtrip, native/browser, font/Office visual evidence còn thuộc issue sau.
Không lấy fixture/parser tests làm benchmark hay final web acceptance
[#85](https://github.com/teamfuturetime/document-inteligence/issues/85).

## Hệ quả và điều kiện xem lại

Thêm chi phí font packaging, Office compatibility và đo text để phân trang; PNG có
giới hạn cứng thay vì cắt nội dung. XLSX numeric không hứa exact 16 digits trong Excel;
người đọc cần exact text/JSON khi vượt miền precision. Metadata và mọi trường đều
truy về artifact; không mở rộng truy cập owner hoặc đưa raw source vào file.

Xem lại ADR nếu thêm batch/custom templates/ảnh gốc/line items/Android export UI,
đổi miền tiền/schema, yêu cầu file latest tại lúc gửi xong, lưu file lâu dài, exactly-once
delivery hoặc public deployment. Không tự mở các phạm vi đó trong #129.
