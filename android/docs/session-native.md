# Native session client #96

Client trong cùng app #95: Java transport/cookie/session core ở `org.docintel.client`,
Android JSON/gateway/ViewModel ở `vn.edu.docintel.android.session`, Compose ở `ui/SessionPanel`.
Backend domain/OpenAPI giữ nguyên. Reviewer: `tuanqtb123-creator` (Tuấn).

## Kết nối

Debug mặc định `http://10.0.2.2:8000`, Origin riêng `http://localhost:5173`.
Nhập địa chỉ/origin của backend rồi chọn **Kiểm tra kết nối**. HTTP chỉ cho
`10.0.2.2`, `127.0.0.1`, `localhost`, `::1` trong resource debug; không subdomains.
Resource main/release từ chối cleartext, không tùy biến TLS trust/certificate checks.
Release không có backend mặc định; địa chỉ và Origin phải HTTPS.

Backend phải bật auth session; local mode được báo rõ. Theo [#218](google-readiness.md),
probe hiện chỉ GET readiness/capabilities; health có thể kiểm riêng để chẩn đoán.
Readiness 503 không cho provider chạy; `ocr_ready=false` chặn Local nhưng không chặn
Google có model/schema hợp lệ. UI phải dùng trạng thái provider gắn session hiện hành.
Upload/OCR/review được tích hợp ở các PR sau #96; Google send/consent vẫn thuộc #221/#222.

Login gửi JSON theo Credentials, Origin allowlisted và X-Requested-With; logout
gửi cookie + CSRF. Jar riêng trong bộ nhớ cho mỗi client, không dùng global jar.
Đổi account gửi cookie cũ trên cùng backend để server thu hồi phiên trước; cookie/ACK
của request cũ không được cài lên owner mới. Không follow redirect hoặc tự retry write.
401, anonymous/expired/revoked và 403 được phân biệt; 403 không mặc định là logout.

Password không dùng rememberSaveable/SavedState, được bỏ khỏi field ngay khi submit,
background hoặc recreation. Các char/byte buffers do client sở hữu được xóa sau call;
platform JSON/text APIs vẫn có thể tạo String tạm trong heap, không hứa secure-memory erasure.
Cookie, CSRF, password, response bodies và provider messages không được ghi log/UI lỗi.

ViewModel giữ client/operation qua configuration recreation. Khi app vào background,
ẩn verified owner và hủy operation; resume chỉ refresh/read, không replay login/logout.
Lỗi mạng không được hiển thị như phiên đã xác minh. Process restart bắt đầu chưa cấu hình,
không khôi phục cookies/tokens. **Ngắt kết nối trên thiết bị** chỉ xóa state/jar local;
**Đăng xuất** gọi server, lỗi ACK được báo là chưa xác nhận logout trên backend.

Correction R106-01: logout xóa cookie/owner/generation ngay khi nhận intent, trước launch/IO.
Request cũ được chụp riêng và chỉ gửi một lần; cancel/close/late ACK không xóa login mới.
Nếu hủy trước gửi thì chỉ xác nhận xóa local, không khẳng định server đã revoke và không
tự replay logout khi resume. [Regression và evidence](../../docs/reports/android-logout-cancellation-2026-12-05.md).

## Kiểm tra từ checkout sạch

Dùng pins và SDK/JDK theo [Android README](../README.md); cùng toolchain #95/#97.
Dependencies bổ sung pin Lifecycle 2.10.0, coroutines 1.10.2.

```sh
cd android
./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
./gradlew :app:assembleDebugAndroidTest :app:assembleRelease :app:lintRelease
```

Gradle có JUnit bridge chạy đủ sáu nhóm host core (không để các main-only tests bị bỏ qua).
JVM ViewModel dùng scheduler kiểm soát được và drain continuation, không dựa vào sleep.
Native JSON/gateway/Compose tests với doubles khác với native TCP proof bên dưới.

## Backend synthetic dành riêng cho native proof

Fixture ở `backend/tests/android_session_server.py`, bind duy nhất `127.0.0.1`.
Chọn runtime mới hoàn toàn; script từ chối tái sử dụng thư mục có sẵn. Chạy từ repo root:

```sh
uv run --project backend --locked python backend/tests/android_session_server.py \
  --runtime runtime/android-session-proof-new --port 18096
```

Fixture có hai account synthetic `alpha`, `beta`; test passphrase nằm trong test source,
không phải account/default password của app hay backend production. Mỗi owner có một
document synthetic queued, seed trực tiếp SQLite; không upload/inference/fixture OCR.
Control routes `/__proof/expire/alpha` và `/__proof/revoke/alpha` chỉ tồn tại trong fixture;
regression xác minh production `create_app` không có routes này. Không dùng fixture để deploy.

Chạy AVD dành cho task, chọn serial rõ và để backend trên máy host:

```sh
cd android
ANDROID_SERIAL='<task-emulator>' ./gradlew :app:connectedDebugAndroidTest
```

NativeSessionProofTest mặc định dùng `http://10.0.2.2:18096`; có thể truyền
`-Pandroid.testInstrumentationRunnerArguments.proofBaseUrl=http://10.0.2.2:18096`.
Full suite cần fixture đang chạy; không có assume/skip khi backend chưa sẵn sàng.
NativeSessionUiTest kiểm UI login→recreation→logout trên cùng fixture.

Nghiệm thu TCP: health/readiness/capabilities; login/cookie roundtrip; CSRF/Origin/
X-Requested-With rejection; anonymous/expired/revoked; account switch thu hồi cookie cũ;
list/detail theo owner và foreign read/write 404. Không thay đổi backend security/defaults.

## Handoff

#98 kế thừa session client và cancellation, cần bind input/operation/polling với owner;
không gửi URI/preview thay raw bytes hoặc tự replay writes khi đổi account.
SelectedImage của #97 là snapshot URI/MIME/name?/actual bytes/SHA256; reopen cần kiểm lại
permission/MIME/size/digest, preview bitmap không phải payload. Agreement/review riêng được
ghi tại Discussion #102 và PR liên quan; tài liệu này không tự nhận Tuấn đã đồng ý.

#100 kiểm toàn workflow sau #98/#99 tích hợp. Chưa chứng nhận OCR quality, API24/device
coverage, real device, screen reader, production HTTPS server hoặc release deployment.
