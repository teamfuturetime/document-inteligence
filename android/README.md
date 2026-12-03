# Android client

Khu vực Android trong monorepo theo yêu cầu owner04/12/2026. Web ở `frontend/`,
backend/domain ở `backend/`, OCR ở `pipeline/`; API chuẩn ở [contracts](../contracts/README.md).
Android là client gọi backend, không mang Tesseract/models hoặc gold vào APK.

**Trạng thái:** mới có nền tổ chức và hướng dẫn; chưa có Gradle project/APK/build đã chạy.
Issue [#95](https://github.com/teamfuturetime/document-inteligence/issues/95) do Tuấn phụ trách
sẽ tạo app Kotlin/Jetpack Compose, pin toolchain và wrapper/checksum, build/lint/tests CI.
Không chạy lệnh Gradle trên thư mục này trước khi bootstrap được tích hợp.

## Làm việc song song

- Tuấn: #95 khung/build → #97 Photo Picker/preview → #99 review/null/CAS/export UI.
- Trí: #96 kết nối/session proof → #98 upload/status/API → #100 nghiệm thu Android.
- PR Android của Trí: Tuấn review. PR Android của Tuấn: Trí review, kể cả session proof và
  nghiệm thu. Không dùng approve của chính tác giả hoặc agent giả tài khoản reviewer.
- Chờ từng người xác nhận nhận việc trên issue. Một task chính đang code; review chéo có
  thể song song. Owner tự chuyển Ready khi bản tích hợp đủ checks, không tự merge.

Cha [#94](https://github.com/teamfuturetime/document-inteligence/issues/94), điều phối #40.
[Xem phân công và API/transport gates](../docs/team/android-delivery.md).

## Bước kết nối đầu tiên

Backend tiếp tục bind loopback trên máy phát triển, emulator trên cùng máy dùng
`10.0.2.2:<port-backend>`. Native client không có browser CORS enforcement nhưng backend
vẫn kiểm Origin/CSRF/session; không coi bỏ CORS là xác thực mobile.
Backend hiện login đòi Origin allowlisted và X-Requested-With, session dùng cookie+CSRF;
Secure-cookie/HTTP debug cần proof #96. Không hứa session dùng được qua HTTP emulator
trước khi kiểm chứng. Không bỏ TLS validation hoặc nới auth để demo.

Tách cấu hình debug/release; HTTP chỉ ngoại lệ debug có phạm vi sau review. Release dùng
HTTPS. Điện thoại thật, LAN/public bind, camera, background upload và offline editing
chưa nằm lát cắt đầu; phải có scope/proof riêng. Dùng synthetic/sample hợp lệ.

## Ranh giới dữ liệu và nghiệm thu

Upload raw PNG/JPEG bytes theo OpenAPI (không mặc định multipart), data_origin đúng và
Idempotency-Key ổn định cho retry cùng operation. 202 là accepted, chưa phải OCR hoàn tất.
Readiness/capabilities và polling bounded/cancel; không tự replay write sau đổi account.
Prediction tách review; reviewed null là xóa; run/revision/status CAS và 409 comparison;
confirm/export từ revision persisted, không dùng state UI làm nguồn JSON chuẩn.

Mock UI/API phải gắn nhãn; native backend/emulator/thiết bị thật ghi riêng. Android có thể
phát triển trước candidate OCR cuối; quality target và nghiệm thu OCR/web vẫn theo #76/#84/#85.
Không coi app build hoặc fixture pass là OCR benchmark.

## Repo và công cụ

Bootstrap #95 sẽ tạo `android/app/`, Gradle wrapper và cấu hình pin; không tách thêm repo.
Lớp UI/state, data/API/session và domain/client models có ranh giới trong một app module
trước; chưa tạo nhiều Gradle modules khi chưa cần. Trí/Tuấn thống nhất interface selected
input và state/error trước ghép, dùng generated contract hoặc mapping có drift checks.
Không sửa bản generated backend bằng tay, không thêm backend/mobile schema cạnh tranh.

Không commit local.properties, SDK, .gradle, build/APK, keystore/password, token, DB/uploads
hoặc ảnh người dùng. CI Android ở bootstrap phải được kiểm thực, không bỏ/giảm Product checks
hiện hành; mọi trạng thái chưa chạy ghi Pending/Blocked.

Nguồn: [Emulator networking](https://developer.android.com/studio/run/emulator-networking-address),
[Network security](https://developer.android.com/privacy-and-security/security-config),
[Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker).
