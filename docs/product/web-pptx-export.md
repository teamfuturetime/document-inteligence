# Tải báo cáo PowerPoint trên web — EX-11 / #139

Lưu và xác nhận bản mới nhất, chọn **PowerPoint (PPTX)** trong **Định dạng xuất**,
rồi bấm **Xuất PowerPoint (PPTX) đã xác nhận**. JSON giữ mặc định; chỉ chọn format
không gửi request. Đây là báo cáo chỉnh sửa được cho tài liệu đang chọn, chưa phải
dashboard tổng hợp nhiều tài liệu; không phục dựng bố cục ảnh nguồn.

Shared authenticated Blob helper tải nguyên bytes của
`GET /api/v1/documents/{id}/export/pptx?run_id=...&revision=...` với identity của bản
persisted confirmed. Filename `document-{id}-r{revision}.pptx`, MIME
`application/vnd.openxmlformats-officedocument.presentationml.presentation`.
Frontend không tạo PowerPoint từ form. Hỗ trợ invoice v1, đơn đề nghị và invoice v2
đủ headers/items qua [backend mapping](pptx-invoice-v2.md).

Giữ shared latest run/revision, confirmed/valid, dirty/unsaved và save/confirm/export
busy guards. Trong khi tải, selector và sửa/thêm/xóa/khôi phục dòng invoice v2 bị
khóa; duplicate activation cùng lượt chỉ có một request. Abort, đổi document/run,
session expiry/logout/change hoặc session verification vô hiệu hóa bytes cũ. Không
replay sau login/reconnect; không tự fallback/retry/đổi format. Error envelope không
trở thành attachment. Muốn thử lại hoặc chuyển format, người dùng tự bấm xuất.

Lỗi giữ code/request ID đúng lần gọi hiện tại; retry hoặc đổi format bỏ diagnostics
cũ theo shared implementation. Không áp PNG pixel limit hoặc XLSX cell guidance cho
PowerPoint. Object URL được cleanup sau khi browser nhận bytes, anchor bị gỡ; focus
trở lại action hoặc error alert, không giành lại focus khi người dùng đã chuyển đi.

PPTX dùng editable text/tables 16:9 và continuation slides. Backend đặt typeface
Noto Sans, **không embedded font**; không bảo đảm mọi máy/Office engine hiển thị
giống nhau. [Evidence EX-11](../reports/web-pptx-export-139-2026-12-20.md) phân biệt
UI downloads/readback mới với visual evidence kế thừa từ #138.
