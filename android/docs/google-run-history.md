# Google run metadata và reprocess — #226

Phụ thuộc transport [#222](google-upload.md), parser [#219](invoice-v2.md) và
readiness #218; kế thừa history #199 và reprocess/CAS #206. Không xây editor v2,
không gọi Google từ app, không thay backend hoặc tự chuyển provider sang Local.

## Metadata

`RunRecognition` chỉ giữ provider, model, primary_model, primary_error và error_code
server trả về; không giữ arbitrary provider metadata trong HistoryRun. History và
reprocess hiển thị model thực tế cho run succeeded, model được ghi nhận cho lượt
thử ở trạng thái khác. Chỉ báo fallback thành công khi run succeeded, không có
error_code và model khác primary_model với primary_error được ghi nhận. Không suy
thành công từ tên Gemma, không tính giá/score hoặc tự gán model khi thiếu metadata.

Phân loại key/auth, quota, timeout, phản hồi sai/cắt, blocked, config changed,
configuration, network và unavailable; mã lạ giữ nhãn lỗi chung cùng error_code.
Metadata sai kiểu bị từ chối tại decoder. Không dùng thông báo raw Google làm log.

## Consent và CAS

`ReprocessTarget.provider` giữ provider của tài liệu hiện hành. Google được nhận
biết qua metadata provider, invoice v2 hoặc mã lỗi GEMINI khi metadata thiếu; không
hạ thành Local trong trường hợp đó. Local vẫn giữ điều kiện Tesseract/features v1;
Google cần Google-ready v2 và extraction/persistence, không đòi OCR Local.

Chuẩn bị chỉ probe/GET và tạo ticket từ terminal latest run. Ticket Google chưa
có quyền POST; `body()`/repository đều chặn trước send. Hộp thoại giải thích gửi
lại đúng ảnh đã lưu, khả năng fallback và phí. Checkbox khởi đầu false, không
rememberSaveable; đổi ticket, hủy, pause và Activity recreation không khôi phục
consent cũ. Checkbox không gửi mạng. Nút xác nhận rõ ràng gọi `confirmGoogle(true)`;
đường `confirm()` cũ không thể gửi Google.

Request Google chỉ có expected_run_id/provider=gemini/send_to_google=true. Local
body expected_run_id giữ nguyên. Double tap bị phase gate chặn; 409 chờ đối chiếu;
unknown ACK/timeout chỉ GET recovery và không tự POST. Đổi owner hoặc navigation
không an toàn làm mất ticket/quyền gửi. Latest GET không đòi admission hoặc consent
gửi mới, không ghi đè local draft. Vòng đời và chốt review/export hiện hành giữ nguyên.

## Kiểm chứng

JVM `RunRecognitionTest` và `GoogleReprocessTest`: metadata trực tiếp/fallback/cả
hai thất bại/thiếu metadata, phân loại lỗi, exact JSON CAS, default confirm/refusal,
new ticket, double tap, 409/unknown ACK, pause/owner/navigation và timeout.
`GoogleReprocessPanelTest` chạy Activity rotation/recreation thật trên API36 với
metadata/callback có kiểm soát; không phải gọi Google hay submit backend thật.
Suite reprocess cũ dùng fixture HTTP/auth/CAS/SQLite có admission/completion có
kiểm soát, không OCR. CI chỉ compile instrumentation, không chạy emulator.

Google live không chạy theo lựa chọn người dùng. API24, thiết bị thật, release và
full editor/export v2 của Tuấn nằm ngoài bằng chứng lượt này. #227 phải ghép các
phần còn thiếu trước khi nghiệm thu toàn luồng; không coi các lớp kiểm tra là OCR benchmark.
