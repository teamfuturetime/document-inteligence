# Android session #96 — native verification 05/12/2026

congtri2103, có Codex hỗ trợ. Source kiểm chứng `740e6b0c820507278497ac3e927307a6d2d7fe36`,
base main `f2a92012cab331dc5554d3fb0a3cfd3d55e9e6fd`. Mười commit preparation được giữ,
bootstrap #103 được merge vào nhánh hiện có. [Receipt và source hashes](../evidence/android-session-native-2026-12-05.json),
[runbook tái lập](../../android/docs/session-native.md).

## Hành vi đã triển khai

Android JSON mapping strict/UTF-8; URL debug/release; HTTP debug chỉ loopback/10.0.2.2,
release resource cleartext=false và TLS mặc định. Gateway chạy IO, cancel disconnect;
ViewModel epoch chống late results, rotation giữ client, background ẩn owner đến khi refresh.
UI cấu hình backend/Origin, health/readiness/capabilities, login/logout và lỗi riêng;
password không ở SavedState và được bỏ khỏi field sau submit/background/recreation.

Cookie jar riêng, CSRF/Origin/X-Requested-With, no redirect/application write retry.
Account-switch login gửi cookie cũ để backend thu hồi; old ACK/401 không thay account mới.
Sửa một race lifecycle: cleanup của logout cũ không được forget session của login mới.
Backend runtime/defaults/domain/schema/generated contracts không thay đổi.

## Kết quả đã chạy

| Check | Kết quả |
| --- | --- |
| Debug APK, lintDebug | PASS |
| JVM, gồm sáu nhóm Java core qua JUnit bridge | 17 PASS, 0 failures/errors/skips |
| Full instrumented trên AOSP API36 ARM64 AVD riêng | 22 PASS, 0 failures/errors/skips |
| Unsigned release APK, lintRelease | PASS |
| Compiled release network security XML (aapt2) | cleartextTrafficPermitted=false |
| Full backend/pipeline với loopback permission | 551 PASS, 0 failures/skips |
| Ruff check / format | PASS / 128 files |
| Generated contracts / repository | 29 PASS / 126 Markdown/config/YAML PASS |
| Synthetic data / frozen evaluator | 6 fixtures, 150 parents / 30 historical documents PASS |

22 instrumented: 4 shell, 4 JSON, 3 operational probe, 2 cancellable gateway, 3 controlled
Compose panel, 5 real TCP/session/owner, 1 real Compose→TCP login/recreation/logout.
Controlled gateway tests và native TCP/SQLite evidence được phân biệt; không OCR trong96.
Seed hai document queued trực tiếp SQLite chỉ phục vụ owner checks; không giả là upload thật.

Native TCP xác minh readiness503/ocr_ready=false, login/session/logout, cookie roundtrip,
CSRF/Origin/Requested-With403, expired/revoked→anonymous/401, switch account thu hồi cookie cũ,
owner list/detail và foreign read/write404. Fixture có control routes chỉ trong test source;
ASGI regression xác minh production factory trả404 cho control routes.

Môi trường: macOS arm64, Oracle JDK21.0.1 (khác CI pin Temurin21.0.10), Gradle8.13/AGP8.13.2,
Kotlin2.3.10, Lifecycle2.10.0/coroutines1.10.2, SDK36/BuildTools35.0.0, AOSP API36 ARM64.
SDK/cache/AVD/logs/screenshots/XML/backend runtime nằm ngoài Git trong thư mục task tạm.
Gradle có các configuration/no-source tasks skipped thông thường; test counts không có skips.

## Failed attempts và giới hạn

Lượt build đầu chạy khi source đang được bổ sung nên unit compilation thấy test mới trước main
compilation tương ứng; rerun hoàn chỉnh PASS. Lint bắt includeSubdomains và LocalContext cast;
đã đặt false cho từng debug domain và dùng LocalActivity, không suppress/baseline hoặc hạ gate.
Test fixture ban đầu đọc app.routes.path gặp FastAPI IncludedRouter; thay bằng HTTP checks thật
đối với production app. Backend checker lần đầu dùng venv Python3.12 không tương thích; lượt
regression cuối dùng Python3.14 đúng requires-python. Các failures cũ giữ trong local logs.

Không chứng nhận API24/real device/screen reader/production HTTPS/OCR quality hoặc whole workflow.
Native session proof không thay acceptance #98/#99/#100. CI và independent review còn theo PR
đúng head; reviewer cần thiết: **Tuấn — tuanqtb123-creator**. Không tự merge hoặc đóng issue.
