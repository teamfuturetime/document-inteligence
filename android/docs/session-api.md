# Session/API Android — chuẩn bị #96

Preparation dưới đây là lịch sử. Xem [triển khai native hiện tại](session-native.md) và
[kết quả kiểm chứng 05/12](../../docs/reports/android-session-native-2026-12-05.md).

Owner `congtri2103`, reviewer dự kiến `tuanqtb123-creator`; Codex hỗ trợ.
Base ban đầu `da04ccf916628137f2f3360ec0cba3cc50a5ef83` (PR #101 đã merge).
Ngày 05/12 đã merge main `f2a9201` với bootstrap #103 vào nhánh hiện có, giữ lịch sử.
Backend app 0.6.0, [OpenAPI](../../contracts/generated/openapi.json),
[domain auth](../../backend/src/docintel/domain/auth.py) và
[session endpoints](../../backend/src/docintel/api/auth.py) là nguồn chuẩn.

## Phần triển khai độc lập

#95 của Tuấn giữ Gradle/Kotlin/Compose/app shell/pins/CI; #96 giữ API/session.
Đã thấy [PR #103](https://github.com/teamfuturetime/document-inteligence/pull/103)
ở `51ddd988`, namespace `vn.edu.docintel.android`, minSdk 24, JVM target 17;
đây là source đang review, chưa coi đã tích hợp/nghiệm thu.
Mã transport/session thuần Java được chuẩn bị dưới package `org.docintel.client`
trong cùng `android/app` để Kotlin có thể gọi, không tạo app/Gradle module thứ hai.
Đây là proposal interface để Tuấn góp ý, chưa là interface hai người đã thống nhất.
JSON adapter, coroutine/ViewModel binding, manifest/network-security debug và emulator
phải được tích hợp/kiểm trên bootstrap #95 trước nghiệm thu #96.

| Endpoint | Client cần giữ |
| --- | --- |
| `GET /api/v1/health` | Liveness, không chứng minh OCR ready |
| `GET /api/v1/readiness` | 200/503 cùng Readiness schema, không retry write |
| `GET /api/v1/capabilities` | `ocr_ready`, limits/media types là gate trước upload |
| `GET /api/v1/auth/session` | `{mode,user,csrf_token}`; local khác session, user null là anonymous |
| `POST /api/v1/auth/login` | JSON Credentials; Origin allowlisted, `X-Requested-With: docintel`; lưu cookie theo backend origin |
| `POST /api/v1/auth/logout` | Cookie, CSRF; 204; cleanup client kể cả mất ACK, không tự replay |

Credentials: username `[a-z][a-z0-9_-]{2,31}`, password 12–128 ký tự theo domain.
Cookie `docintel_session`, Path `/api/v1`, HttpOnly, SameSite=Lax; Secure mặc định.
Các write đã xác thực gửi `X-CSRF-Token`; cookie/password/CSRF không lưu log hoặc Git.
401 vô hiệu hóa session hiện hành; 403 không tự coi là logout hoặc tự retry.
Request/ACK cũ không được thay session/cookie/UI của account mới.

## Transport profile

Release chỉ HTTPS. Debug HTTP chỉ loopback host rõ (`127.0.0.1`, `localhost`, `::1`)
hoặc alias emulator `10.0.2.2`; backend vẫn bind loopback. Không theo redirect và
không tắt TLS validation. Base URL không nhận userinfo/query/fragment/path tùy ý.
Origin là cấu hình allowlist riêng, không suy từ host emulator. Backend chỉ cho
`session_cookie_secure=false` khi origins là loopback rõ; không tự thêm origin
`http://10.0.2.2` vào profile insecure hoặc thay backend validators để demo.
Proof debug không cấp quyền cho release/LAN/public hoặc thiết bị thật.

## Mốc → issue → branch/PR → checks → dependency

Tất cả các mốc dưới thuộc #96, branch `feat/96-android-session-proof`, một PR Draft
khi có quyền mạng/ghi. Mỗi mốc có code và regression liên quan, kiểm xong mới commit.

1. Contract/ranh giới và nội dung trao đổi với Tuấn → repository/link checks → main nền.
2. Base URL policy + regression HTTP/debug/release → JVM compilation/tests → không cần SDK.
3. Session generation/state invalidation → late-ACK/account-switch tests → policy.
4. Cookie jar theo backend/account → Secure/Path/domain/cleanup tests → policy.
5. Bounded HTTP transport → redirect/timeout/limit/cancel doubles → policy.
6. Session handshake với codec port → login/logout/401/403/stale-response tests → transport/state/jar.
7. Backend ASGI contract checks → real endpoints/SQLite, không gọi là emulator/TCP → backend hiện hành.
8. Báo cáo, commands và handoff → full focused checks → ghi phần chờ #95/emulator rõ ràng.

#98 upload và #100 E2E tiếp tục sau bootstrap/session proof; không làm thay #95/#97/#99.
Số commit đi theo các mốc thật, không quota, commit rỗng hoặc chia từng dòng/file.

## Evidence và blocker lúc bắt đầu

## Kế hoạch hoàn thiện sau bootstrap (05/12)

Đầu ra vẫn là #96 → `feat/96-android-session-proof` → một PR cho session proof;
#98 upload và #100 whole-flow không gộp vào đây. Mười commits core đã có được giữ nguyên.
Các mốc tiếp theo có regression/check tương ứng và commit khi hoàn chỉnh:

1. Đồng bộ bootstrap và cập nhật kế hoạch/ranh giới → kiểm diff/source của #103.
2. JSON codec theo backend Credentials/SessionState → native valid/invalid/Unicode tests.
3. Debug/release URL và network security → native policy checks, release HTTP denied.
4. Health/readiness/capabilities → strict JSON mapping và bounded transport tests.
5. Adapter session/background cancellation → coroutine tests và host core regressions.
6. ViewModel cấu hình, epoch và lifecycle → late-response/cancel/recreation tests.
7. UI kết nối, credentials và logout → Compose tests; không lưu password vào SavedState.
8. Resume validation/offline recovery → native expired/revoked và owner switching.
9. Gradle chạy cả host core tests → JUnit bridge, không để tests chỉ có main bị bỏ qua.
10. TCP backend/emulator proof → health/readiness/session/cookies/CSRF/two-owner evidence.
11. Runbook/evidence/handoff → build/lint/tests/contracts/repository, phần chưa chạy ghi rõ.

Mỗi mốc có thể gồm vài thay đổi hoàn chỉnh theo lỗi/hành vi thật; không tạo commit rỗng,
chia từng dòng hoặc nhận số commit là bằng chứng chất lượng. Main backend/contracts giữ nguyên.
SDK/cache/AVD/backend runtime dùng thư mục tạm, không đưa vào Git.

Máy quan sát: JDK/Javac 21.0.1; chưa có Android SDK, Gradle, Kotlin, adb/emulator hoặc
Tesseract trên PATH. Sandbox hiện chặn cả bind socket loopback (`PermissionError`),
nên không thể báo TCP/emulator/native OCR pass. Tests dùng connection doubles phải
ghi doubles; TestClient dùng ASGI trong process phải ghi ASGI, không gọi HTTP socket.
Discussions #102 chưa đọc/đăng được: connector không hỗ trợ endpoint; CLI không ra mạng.
Nội dung phối hợp chuẩn bị ngoài Git, không coi Tuấn đã đồng ý hoặc đã nhận review.
[Báo cáo preparation](../../docs/reports/android-session-preparation-2026-12-04.md)
ghi checks thực chạy, failures do môi trường và gates còn thiếu.

Nguồn chính thức: [HttpURLConnection](https://developer.android.com/reference/java/net/HttpURLConnection),
[CookieManager](https://developer.android.com/reference/java/net/CookieManager),
[emulator loopback](https://developer.android.com/studio/run/emulator-networking-address).

## Google capabilities (API 0.12 and 0.13)

Android accepts the optional string array `gemini_models` and nullable string
`gemini_fallback_model` introduced by #313. Older responses default to an empty
list and no fallback. Neither field grants Google access or consent. The selected
model, explicit error field, invoice schema and verified session still govern
availability. Unknown keys, duplicate keys and incorrectly typed values fail the
probe. Connecting only reads readiness and capabilities.
