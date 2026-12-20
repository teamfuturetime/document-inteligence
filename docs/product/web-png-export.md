# Tải phiếu kết quả PNG trên web — EX-09 / #137

Lưu và xác nhận bản mới nhất, chọn **PNG** trong **Định dạng xuất**, rồi bấm
**Xuất PNG đã xác nhận**. JSON vẫn là mặc định; chọn format không gửi request.
PNG là phiếu kết quả từ dữ liệu đã xác nhận, không phải ảnh tài liệu gốc.

Shared authenticated Blob download gọi
`GET /api/v1/documents/{id}/export/png?run_id=...&revision=...`, sử dụng identity
và revision persisted của bản confirmed. Bytes backend được giữ nguyên, filename
`document-{id}-r{revision}.png`. Không dựng ảnh trên frontend hoặc lấy giá trị form
chưa lưu. Hỗ trợ invoice v1, đơn đề nghị và invoice v2 đầy đủ items theo
[mapping backend](png-invoice-v2.md).

Nếu nhận HTTP422 `EXPORT_TOO_LARGE`, nội dung quá dài để xuất PNG. Chọn
**Word (DOCX)** hoặc **Excel (XLSX)** rồi tự bấm nút xuất tương ứng. Không tự
fallback, đổi selection, retry hoặc replay sau đăng nhập/reconnect. Excel có
guidance riêng cho giới hạn ô, hướng dẫn chọn JSON; không áp giới hạn ô vào PNG.
Mỗi lần retry thủ công hoặc đổi format giữ diagnostics của đúng request hiện tại;
lỗi cũ được bỏ khi đổi format. Giữ error code/request ID khi cần hỗ trợ.

Giữ shared guards: latest persisted run/revision, succeeded/confirmed/valid,
dirty/unsaved, busy/save/confirm/export và backend/session availability. Trong khi
tải, selector và sửa/thêm/xóa/khôi phục dòng invoice v2 bị khóa. Kích hoạt trùng
cùng lượt chỉ gửi một request. Đổi document/run, teardown editor, abort hoặc thay
đổi session vô hiệu hóa bytes đến muộn. Error envelope không trở thành file PNG.
Object URL cleanup và focus restoration theo shared implementation; không giành
lại focus nếu người dùng đã chuyển sang control khác.

PNG nền trắng, rộng1600px, cao tối đa10000px và không quá16 triệu pixel. Font đóng
gói phía backend; không cần font/canvas trên browser. Decode xác nhận cấu trúc và
kích thước, không chứng minh toàn bộ chữ lossless. Xem
[browser/native evidence và giới hạn](../reports/web-png-export-137-2026-12-20.md).
