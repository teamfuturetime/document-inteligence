# Tải báo cáo Word trên web — EX-07 / #135

JSON vẫn là định dạng mặc định. Sau khi lưu và xác nhận bản mới nhất, chọn
**Word (DOCX)** trong **Định dạng xuất**, rồi bấm **Xuất Word (DOCX) đã xác nhận**.
Chọn format không tự tải file. Word là báo cáo chỉnh sửa được từ dữ liệu đã xác
nhận, không phải bản khôi phục ảnh hoặc bố cục tài liệu gốc.

Web gọi `/api/v1/documents/{id}/export/docx?run_id=...&revision=...` qua shared
download helper. Tên chuẩn `document-{id}-r{revision}.docx`; bytes do backend
tạo được tải nguyên, không tạo report trên frontend hoặc lấy dữ liệu form chưa
lưu. JSON tiếp tục dùng `/export`, Excel dùng `/export/xlsx`.

Hỗ trợ hóa đơn v1, hóa đơn v2 đủ 21 header/tám trường mỗi dòng hàng và đơn đề
nghị bảy trường. Thứ tự, mã trùng, null/zero, IDs/decimal text và Unicode theo
artifact persisted. Xem [mapping/font requirements](docx-invoice-v2.md).
Noto Sans cần cài trên máy mở để pagination giống mẫu; font không nhúng DOCX.

Nút/selector bị khóa khi bản chưa confirmed/latest/valid, dirty, đang lưu/tải,
backend offline hoặc session không chắc chắn. Trong lúc tải, sửa/thêm/xóa/khôi
phục dòng hàng cũng bị khóa; double click cùng lượt chỉ tạo một request.
Logout, đổi user, xác minh session hoặc hủy làm mất hiệu lực bytes đến muộn;
không replay tải sau reconnect/login. Object URL được thu hồi sau khi browser
nhận download; focus trở lại nút nếu người dùng chưa chuyển focus nơi khác.

Nếu lỗi, giữ mã lỗi và request ID của **lần hiện tại** để hỗ trợ. Retry hoặc
đổi format không dùng lại diagnostics cũ và không tự gửi thêm request. Word có
hướng dẫn thử lại/chọn JSON thủ công, không áp thông báo giới hạn ô Excel.
401 yêu cầu đăng nhập lại; 404/409 cần kiểm lại document/bản mới nhất theo thông
báo. Không tự fallback JSON. Excel vẫn giữ hướng dẫn `EXPORT_TOO_LARGE` riêng.

[Browser download/readback và keyboard/theme evidence](../reports/web-docx-export-135-2026-12-20.md).
Backend #134 đã tích hợp nhưng nghiệm thu còn theo dõi riêng; #135 không xác
nhận thay approval/nghiệm thu #134. PNG/PPTX ngoài scope, chưa bắt đầu #136.
