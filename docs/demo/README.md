# Từ ảnh hóa đơn đến báo cáo

Chromium 1440 × 950, main `394096c2`, [HD04 synthetic](../../data/gemini-invoices/images/HD04.png), phản hồi từ [mock Google](../../scripts/e2e_google_mock.py). Số liệu trên trang giới thiệu là minh họa. Ảnh chỉ mô tả web. Xem [biên bản Android](../reports/android-google-227-2026-12-20.md) riêng.

Nhãn `Local · 0.6.0` được hiển thị cố định trong [AppNavigation](../../frontend/src/components/AppNavigation.tsx). Khi chụp ảnh, phiên bản web là `0.6.0` và backend là `0.12.0`. Xem lựa chọn **Local** hoặc **Server** ở bước 2 để xác định cách xử lý tài liệu.

### 1. Trang giới thiệu

![Trang giới thiệu](01-home.png)

### 2. Xem lựa chọn Local và Server

![Xem lựa chọn Local và Server](02-provider.png)

### 3. Chọn HD04 trước khi gửi

![Chọn HD04 trước khi gửi](03-upload.png)

### 4. Kiểm tra trường cạnh ảnh gốc

![Kiểm tra trường cạnh ảnh gốc](04-invoice.png)

### 5. Đối chiếu số lượng dòng đầu

![Đối chiếu số lượng dòng đầu](05-items.png)

### 6. Sửa cách ghi số lượng và đợi lưu nháp

![Sửa cách ghi số lượng và đợi lưu nháp](06-draft.png)

### 7. Xác nhận rồi chọn PowerPoint

![Xác nhận rồi chọn PowerPoint](07-export.png)

### 8. Mở lịch sử xử lý

![Mở lịch sử xử lý](08-history.png)

### 9. Tìm lại bản đã xác nhận trong thư viện

![Tìm lại bản đã xác nhận trong thư viện](09-library.png)

## Tái lập

Từ [checkout đã cài](../../README.md#bắt-đầu-từ-checkout-sạch), cài Chromium theo README và chạy `npm --prefix frontend run test:gemini` để kiểm tra v2 và năm định dạng với mock. Dùng [demo Tesseract](../../README.md#luồng-hóa-đơn-có-thể-thử-ngay) để đối chiếu trường v1 thật trên ảnh synthetic.

Chạy `uv run --project backend --locked python scripts/check_data.py` trước khi đánh giá. Ghi SHA, split, hash dữ liệu, model và cấu hình. Chỉ đối chiếu nhãn sau inference. Với Paddle, theo [môi trường Windows x64](../reports/paddle-cpu-setup-239.md), [kiểm backend](../reports/paddle-native-backend-246.md) và [đo tài nguyên](../reports/paddle-performance-245.md). Chỉ HD04/09/10 có trong [manifest](../../data/gemini-invoices/manifest.json). Không suy rộng kết quả hoặc chọn cấu hình trên test.
