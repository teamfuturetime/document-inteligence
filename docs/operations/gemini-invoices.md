# Đọc hóa đơn bằng Google AI Studio

## Chạy trên máy

Dùng phiên bản Python, uv và Node trong README. Trong thư mục gốc, chạy
`python3 scripts/dev.py setup` khi chưa cài dependencies. Tạo bản sao
`.env.gemini.example` tên `.env.gemini` nếu chưa có. Không ghi đè file đã có.
Trên macOS/Linux dùng `chmod 600 .env.gemini`. Chỉ nhập khóa vào
`DOCINTEL_GEMINI_API_KEY` trong file riêng. Đừng đưa file hoặc giá trị khóa
vào Git, hội thoại, ảnh chụp, Vite hoặc báo cáo lỗi.

Chạy `python3 scripts/dev.py backend` và `python3 scripts/dev.py frontend`
ở hai terminal. Mở [web local](http://127.0.0.1:5173), chọn **Xử lý tài liệu**
→ **Hóa đơn** → **Google**. Chọn PNG, JPEG hoặc PDF một trang có quyền
chia sẻ rồi bấm **Gửi đến Google để nhận dạng**. Chọn hoặc đổi tệp chưa gửi ảnh.
Không cần tích ô xác nhận riêng. Có thể thử ảnh trong
[data/gemini-invoices/images](../../data/gemini-invoices/images).

Backend đọc `.env`, sau đó `.env.gemini`. Biến môi trường tiến trình ưu tiên
cao hơn. Khởi động lại backend khi đổi cấu hình. Đặt
`DOCINTEL_PROVIDER_MODE=unconfigured` trong `.env` nếu chỉ dùng Google.
Chế độ fixture vô hiệu hóa Google. Tesseract chỉ cần cho Local. Cấu hình
Compose mặc định vẫn dành cho Local. Không mở server ra Internet.

## Đổi model

- `DOCINTEL_GEMINI_MODELS` là mảng JSON các ID được phép.
- `DOCINTEL_GEMINI_MODEL` chọn một ID. Chỉ thay trong file, không gọi API liệt kê.
- `DOCINTEL_GEMINI_FALLBACK_MODEL=gemma-4-31b-it` dùng Gemma 4 31B một lần nếu
  Gemini gặp lỗi tạm thời, quota, model, yêu cầu hoặc JSON. Để trống để tắt.
  Cùng ID với model chính sẽ không gọi lại. Sai khóa, thiếu quyền hoặc chặn
  nội dung dừng ngay. Không tự chuyển sang Local.
- `DOCINTEL_GEMINI_TIMEOUT_SECONDS=60` và
  `DOCINTEL_GEMINI_FALLBACK_TIMEOUT_SECONDS=120` là timeout kết nối/đọc của
  từng request. Khi cả hai chậm, thời gian chờ cộng dồn.
- `DOCINTEL_GEMINI_MAX_OUTPUT_TOKENS=8192` và
  `DOCINTEL_GEMINI_TEMPERATURE=0.0` cấu hình sinh kết quả. Kiểm tra khả năng
  của model khi đổi ID. Không khai báo tên ngoài danh sách để thử vận may.

Mỗi run có thể gửi ảnh hai lần và phát sinh phí. Không tự chạy lại khi lỗi.
Kiểm tra hạn mức, điều khoản và giá của dự án trước khi gửi. Chỉ gửi dữ liệu
synthetic/sample được phép, không có thông tin cá nhân thật. Không có giới hạn
chi tiêu theo ngày ở ứng dụng. Xem [ADR 0014](../decisions/0014-gemini-invoices.md).

## Đối chiếu

Lịch sử cho biết model và lỗi dẫn tới dự phòng. Bấm **Gửi lại đến Google**
để tạo lần xử lý mới ngay, không có hộp thoại xác nhận. Thao tác có thể phát sinh phí.
Kiểm tra số 0 đầu, số lượng thập phân, giảm giá từng dòng và toàn đơn.
Giữ trống khi thiếu giá trị. Chọn giá đã gồm thuế hoặc thuế cộng ngoài khi có
căn cứ. Cảnh báo số học tính trên bản lưu gần nhất, không tự sửa dự đoán.
Định dạng sai chặn xác nhận. Lưu nháp → tải lại → xác nhận → xuất JSON.
Không có hộp tọa độ hoặc confidence từ hai model trong phiên bản này.

## Kiểm thử

- `npm --prefix frontend run test:gemini` chạy Chromium với Google mô phỏng,
  SQLite tạm và backend không bật Tesseract.
- `uv run --project backend --locked python scripts/check_invoice_api.py --send-synthetic HD04 HD09 HD10`
  gọi thật. Thêm `--fallback-only` để chạy riêng model dự phòng.
  Script kiểm tra SHA-256 rồi gửi PNG. Chỉ đọc expected sau khi model trả kết quả.
  Đối chiếu dòng theo vị trí, không dùng mã hàng làm khóa. Chênh lệch số lượng là
  chênh lệch ròng, có thể bỏ sót trường hợp vừa thiếu vừa thừa.
- [Kết quả thử ba ảnh](../evidence/gemini-invoices.md) chỉ dùng để kiểm tra chức năng.

## Giới hạn Android

Giữ luồng Google trên web. Android hiện chỉ xác minh JSON 1.0.0 trong
[ReviewExports.kt](../../android/app/src/main/java/vn/edu/docintel/android/review/ReviewExports.kt).
Chỉ dùng Android với hóa đơn Local và đơn đề nghị v1. Không xác nhận hóa đơn
Gemini từ Android vì màn hình đó chưa đối chiếu được các ô chi tiết.
Nghiệm thu Android v2 cần hiển thị bảng trước khi xác nhận và kiểm tra snapshot
đầy đủ, gồm số dòng và từng ô, trước khi cho phép lưu export.
