# Thử API hóa đơn ngày 19/12/2026

Bộ synthetic-v1 tại [manifest](../../data/gemini-invoices/manifest.json)
do chương trình tạo theo mô tả HD04/09/10. Không có bộ ảnh gốc trong workspace.
Ba ảnh dùng chung bố cục và nhãn do cùng chương trình sinh, chưa qua gán nhãn
độc lập. Không dùng để công bố chất lượng thực tế.

Mã đối chiếu [799eca8](../../scripts/check_invoice_api.py), prompt vi-invoice-1,
model phản hồi gemini-3.5-flash-lite. Kết quả một lượt chạy ba mẫu.

| Mẫu | Thời gian (ms) | Tổng token | Dòng đúng / nhãn | Tổng thanh toán | Khác biệt ngoài dòng |
|---|---:|---:|---:|---|---|
| HD04 | 1528 | 1622 | 1/1 | Khớp | Không |
| HD09 | 2051 | 1636 | 1/1 | Khớp | Không |
| HD10 | 2432 | 1714 | 2/2 | Khớp | discount_amount toàn đơn và service_fee |

Không thừa hoặc thiếu dòng trên ba ảnh. Các trường trống ở cả hai bên được tính
là khớp. Token là totalTokenCount của lần chạy bảng trên. Không suy ra chi phí
thanh toán khi chưa đối soát billing. Một lần thử kết nối HD04 trước đó không
nằm trong bảng.

Gemma 4 31B gọi riêng trên HD10 gặp lỗi dịch vụ. Khi mô phỏng lỗi model chính
và gọi Gemma thật trên HD10, request hết thời gian chờ 60 giây. Thử đường
dự phòng trên HD04 với timeout 120 giây trả HTTP 200 và một dòng. Chưa xác minh
độ đúng từng trường của Gemma. Đây là lý do tách cấu hình timeout dự phòng.
