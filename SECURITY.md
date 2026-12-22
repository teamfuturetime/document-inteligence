# Bảo mật trong phạm vi demo local

## Truy cập và dữ liệu

Giữ loopback và chỉ dùng dữ liệu synthetic hoặc sample có quyền. Mặc định `DOCINTEL_AUTH_MODE=local` dùng chung không gian tài liệu trên máy, không yêu cầu đăng nhập. Khi cần tách người dùng, sao lưu rồi làm theo [session và ownership](docs/operations/auth-ownership.md). Xác minh cookie, origin và quyền chủ tài liệu trên từng thao tác, kể cả chạy lại và tải báo cáo. Session không đủ để mở dịch vụ ra Internet.

- [Upload](docs/operations/upload-ingress.md) có giới hạn thời gian, số lượt đồng thời và dung lượng. Chỉ nhận PNG/JPEG và [PDF một trang](docs/operations/single-page-pdf.md). Giữ bản gốc, preview, SQLite, backup và export ngoài Git. Xem OCR và tên tệp là dữ liệu không tin cậy, tránh dựng HTML trực tiếp.
- Local dùng Tesseract hoặc profile Paddle thử nghiệm. Khi chọn Server và bấm xử lý, nội dung ảnh có thể được gửi đến Google. Kiểm quyền chia sẻ mỗi lần, kể cả chạy lại. Không đổi provider ngầm khi lỗi.
- [Khóa Google](docs/operations/gemini-invoices.md) thuộc backend. Không đưa khóa vào web, APK, ảnh demo hoặc log. Giữ `.env`, `.env.gemini`, cookie, DB và weights ngoài Git. Nếu lộ khóa, thu hồi ở nhà cung cấp và thay khóa trước khi chạy lại.

## Báo lỗi

Ghi SHA, môi trường, mã lỗi và các bước tái hiện với mẫu giả lập. Loại bỏ header xác thực, URL riêng, nội dung tài liệu và token khỏi bằng chứng.

Kênh báo lỗi riêng của nhóm **TBD**, cần điều phối thiết lập trước khi dùng dữ liệu nhạy cảm hoặc dịch vụ ngoài. Với lỗi không nhạy cảm có thể dùng issue của remote repository đang tồn tại sau khi xác nhận quyền; không đăng secret hoặc thông tin cá nhân lên issue công khai. Chưa có email bảo mật hay private advisory đã cấu hình để công bố.
