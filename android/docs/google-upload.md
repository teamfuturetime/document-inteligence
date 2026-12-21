# Consent-bound Google transport — #222

Phụ thuộc #218 và #219. Sau đồng bộ main, giữ nguyên [UI #221](google-consent.md):
`UploadWorkspace` chuẩn bị `GoogleUploadIntent` qua hai quyết định riêng; thao tác
start hiện vẫn chỉ tạo operation LOCAL. Chưa bật gửi Google từ UI. Transport #222
và UI được kiểm chứng cùng source tree, nhưng chưa có đường UI → POST Google.
Không gọi Google trực tiếp, không có khóa trong app, không suy consent từ readiness.

## Handoff cho #221

Sau hai quyết định riêng về quyền dùng mẫu và đồng ý gửi ảnh (giải thích khả năng
model dự phòng và phí), gọi `GoogleUploadConsent.confirm(lease, image, type,
origin, sampleRightsConfirmed, sendToGoogle)`. Chỉ hóa đơn được chấp nhận. Đưa
`consent.operation()` vào UploadViewModel/AndroidUploadGateway. Hàm không gửi mạng;
chỉ thao tác bấm gửi rõ ràng mới gọi `start`. Operation giữ nguyên lease, instance
SelectedImage, type, origin, provider và key. Gọi lại operation từ cùng consent
cho cùng key; tạo consent mới là key mới. Local dùng constructor mặc định, không
có cờ Google. Không tự copy consent sang operation khác.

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
Coverage UI chuẩn bị consent và transport consent-bound vẫn là hai ranh giới riêng,
chưa chứng minh handoff thu hồi consent xuyên UI → operation → POST. Không sao chép
hai booleans rồi coi đó là liên kết revoke; xem gate tích hợp trong tài liệu #221.

Không dùng controlled PASS để nhận full acceptance #227. Theo yêu
cầu người dùng, chưa gọi Google thật; credential demo không có trong source/tests.
