# Ma trận nghiệm thu các hướng mở rộng – #12

Tài liệu tiếp nối [đánh giá #12](extension-assessment-issue-12.md), tại main
`3ddf4cd6`. [#85](https://github.com/teamfuturetime/document-inteligence/issues/85)
vẫn là gate do owner yêu cầu. Các mục dưới đây là điều kiện nghiệm thu
đề xuất cho một port nếu được giao. Chưa có quyết định triển khai các
schema mới, provider mới hoặc thay validation nền.

## Policy mức trần hóa đơn (VT-045)

Nguồn đã đọc tại `69106d4`, commit triển khai `178cd3ab` của tuanqtb123,
[loader](https://github.com/teamfuturetime/document-inteligence/blob/69106d4/backend/app/services/invoice_policy.py)
và [validation](https://github.com/teamfuturetime/document-inteligence/blob/69106d4/backend/app/services/validation.py).
Code gốc dùng JSON strict, duplicate-key rejection, schema
`invoice-policy-1`, max_total_amount nguyên VND trong miền JSON an toàn.
Loader đọc mỗi lần, lỗi cấu hình không dùng mặc định; test và workflow gốc
stateless, chưa có revision/confirm của nền chung.

| Đầu ra đề xuất | Điều kiện nghiệm thu |
| --- | --- |
| Mapping policy | Chỉ thu hẹp trần của total_amount cho hoa_don; không thay v1/v2 field mapping hoặc tax reconciliation. Policy version/hash gắn vào quyết định confirm nếu owner duyệt. |
| Hiệu lực theo thời gian | Draft đang mở được kiểm trên policy hiện hành; export đã confirm giữ kết quả đã quyết định. Cần quyết định migration nếu lưu snapshot mới. |
| Dữ liệu riêng | Tạo synthetic đúng trần, vượt trần, 0, max-safe, null, kiểu bool/float, draft trước và sau đổi policy; không dùng tỷ lệ OCR để đo validation policy. |
| Evidence | Giữ source span và prediction cũ; validation issue chỉ ghi rule/policy version, field ID, không tạo confidence hay sửa máy. |
| Kiểm tra | Loader fail-closed khi file mất, JSON/encoding hoặc khóa trùng; test concurrent replacement, rollback, revision/confirm/export, invoice v1/v2 và đơn đề nghị regression. |
