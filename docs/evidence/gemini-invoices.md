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

## Đối chiếu lại HD10 trên web với vi-invoice-2

Đã dùng HD10 để điều chỉnh hướng dẫn đọc số 0 ở phần tổng kết. Đây là kiểm tra
hồi quy trên mẫu phát triển đã xem. Chưa có tập độc lập hoặc bằng chứng
rằng thay đổi sẽ sửa mọi lần suy luận. Hai mẫu còn lại trong bảng trên dùng
phiên bản prompt trước đó.

Chromium → upload HD10 qua backend tạm → Google thật → xác nhận revision
không sửa tay → tải JSON 2.0.0. Trường data khớp toàn bộ nhãn sau khi xuất,
gồm hai dòng trùng mã, giảm toàn đơn và phí dịch vụ đều bằng 0.
Model gemini-3.5-flash-lite dùng 1373 token vào và 420 token ra.
Theo [đơn giá Standard](https://ai.google.dev/gemini-api/docs/models/gemini-3.5-flash-lite#pricing)
0,30 USD và 2,50 USD mỗi triệu token tương ứng, lượt này ước tính
0,0014619 USD nếu tính phí. Không gồm các lần thử khác, Gemma hoặc thuế.
Chưa đối soát gói tài khoản và hóa đơn thực.

Chạy có chủ đích từ frontend bằng
`npx --no-install playwright test --config playwright.google-live.config.ts`.
Có thể phát sinh phí. Chỉ dùng HD10 synthetic đã ghim SHA-256. Tắt trace,
không tự retry Playwright. Máy chủ dùng loopback 18811 và SQLite tạm.
Lệnh mặc định `npm run test:gemini` tiếp tục dùng mock.
