# Consent-bound Google transport — #222

## Gửi hóa đơn từ [giao diện Android](google-consent.md) (#326)

Chọn ảnh hóa đơn, chọn Google, bấm Xác nhận ảnh cho Google và đọc cảnh báo về
model dự phòng và chi phí. Xác nhận quyền dùng mẫu và đồng ý gửi rồi bấm
Đồng ý, chuẩn bị. Chỉ nút Gửi ảnh đến Google mới bắt đầu tải ảnh qua backend.
Ứng dụng không giữ API key. Local vẫn là lựa chọn mặc định.

UploadViewModel.startPreparedGoogle kiểm tra intent và tạo GoogleUploadConsent
gắn với quyền có thể thu hồi. Gateway đọc lại model mặc định trước khi gửi.
Nếu mất ACK, người dùng phải xác nhận và bấm gửi lại cùng thao tác để giữ key.
Sau ACK, nút tiếp tục chỉ đọc kết quả qua GET.

UI phải `revoke()` và bỏ consent khi đổi ảnh/type/origin/provider/backend/account,
hủy hoặc rời/tái tạo màn hình. Không lưu consent vào Bundle/preferences. Cần
consent mới nếu người dùng đổi lựa chọn dù bytes/hash giống. Lease cũ vẫn bị
SessionClient kiểm trước mở connection và từng chunk; giữ owner generation,
destination/Origin/cookie/CSRF và không theo redirect.

POST raw bytes giữ filename theo transport hiện hành, document_type, data_origin,
MIME và Idempotency-Key; chỉ GOOGLE thêm `provider=gemini&send_to_google=true`.
Gateway kiểm provider-specific admission và đọc lại đúng encoded bytes/hash.
Consent được kiểm lại trước gửi/chunks; thu hồi không cho POST mới. Một POST đã
gửi tới server có thể đã nhận, vì vậy hủy không có nghĩa rollback server.

Sau ACK, GET không cần consent gửi mới hoặc upload admission. Giữ đúng doc/run,
owner và timeout/cancellation. Mất ACK không retry POST tự động; retry thủ công
cùng operation giữ key. `start` khi busy bỏ qua double tap. Đổi context dùng
`bind`/`clear` hiện hành; callback cũ không khôi phục dữ liệu chủ cũ. Parser #219
không chấp nhận malformed v2 và chốt ghi v2 giữ nguyên trước editor đầy đủ.

## Kiểm chứng

`GoogleUploadTest`: controlled HttpURLConnection/SessionClient codec và scheduler,
không Google/network/OCR thật. Bao gồm query/bytes/headers/key; hai consent riêng;
đổi image/lease/key/origin; revoke trước POST nhưng GET vẫn dùng được; Google-only
admission; 401/403/409/413/422/429/503/lost ACK mỗi ca đúng một attempt; double tap,
pause/retry GET không POST và identity doc/run/input. Giữ ProductHttpTest Local,
UploadViewModelTest, UploadRetryAdmissionTest/R248-01 và strict parser tests.

CI Android có job `Android Google controlled tests` chạy các Google consent/UI,
intent binding, transport, Local/recovery/parser/readiness tests trên emulator
API36. Job không gọi Google hoặc backend thật; báo cáo instrumentation là artifact.
GoogleSendIntegrationTest kiểm tra từ Compose đến ProductHttp với kết nối mô phỏng,
đếm 0 POST sau chuẩn bị và 1 POST sau khi bấm gửi, kiểm tra kết quả hóa đơn v2.

Không dùng controlled PASS để nhận full acceptance #227. Theo yêu
cầu người dùng, chưa gọi Google thật; credential demo không có trong source/tests.
