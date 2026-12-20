# Android Google/v2 protocol packet — 20/12/2026

Trí (`congtri2103`), có Codex hỗ trợ. Refs #227/#217; trạng thái **PARTIAL_PROTOCOL_PASS /
FULL_UI_ACCEPTANCE_BLOCKED**. Người dùng giữ UI của Tuấn và chọn chỉ mô phỏng Google.

## Source và môi trường

- #219 / PR253: `43b5f1e8f9eff4f0cf61b59966231e1701f42b78`, base main `84b2755`.
- #222 / PR254: `ea2ee82ab6858c52414098cfeec77afa8701520b`, kế thừa parser/readiness.
- #226 / PR256: `cc462fbc3b4d129f5de1dd948ac955f3cb47c968`.
- Nhánh packet `test/227-android-google-native` từ #226; chỉ thêm test fixture/native
  tests/tài liệu, production Android/backend không đổi. Final head/CI đúng SHA trên PR.
- macOS13 ARM64, JDK21.0.1, Gradle8.13, SDK36/build-tools35.0.0, emulator36.1.9,
  API36 arm64-v8a, font100%. Runtime/ports/logs/APK/SQLite ngoài Git.
- Google fixture loopback18187; Local reprocess regression fixture18186. Auth data
  alpha/beta synthetic, không dùng credentials người dùng. Không gọi Google/live OCR.

Public demo HTTPS preflight đọc readiness/capabilities: Google có model/không lỗi,
ocr_ready=false. Không login/write demo và không xem đó là Android acceptance.

## Thực chạy

Build `:app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
:app:lintDebug`: **279/279 JVM**, debug/instrumentation APK/lint PASS.

NativeGoogleProtocolTest trên APK vừa build: **2/2 PASS** qua TCP Android→FastAPI,
session/cookie/CSRF, raw PNG upload, bounded poll, product decode/mapping và SQLite.
Ba ảnh HD04/09/10 được tiền nạp theo manifest, không qua system picker. Responses
cố định chọn bằng test control, không đọc expected và không OCR ảnh.

Counters cuối fixture: **7 POST, 7 accepted, 14 GET, 9 provider-boundary calls mô
phỏng; google_executed=false, ocr_executed=false**. Sáu upload (ba direct + ba mode
fallback/both-fail/blocked), một reprocess CAS; không có POST tự động ngoài các lệnh
test explicit. Google consent chưa authorize bị chặn trước send; beta đọc tài liệu
alpha nhận404. Fallback thành công giữ actual model/primary_error; failed run không
bị gắn thành công chỉ vì model dự phòng được ghi nhận.

Bằng chứng #226 kế thừa trên cùng production Android source: 279 JVM, **19/19
Reprocess API36** (14 HTTP/auth/CAS/SQLite controlled-completion +5 controlled UI,
trong đó2 Google panel/rotation), **14/14 controlled upload/v2/history regressions**,
**15 backend session/reprocess fixture tests**. Không gọi 33 ca này là chạy lại trên
packet head hoặc cộng với2 fresh protocol tests thành35 fresh UI acceptance tests.

Fixture Google mới: **4/4 pytest**; full backend/pipeline, Ruff/contracts/repository
và CI đúng final head được ghi trên PR sau khi hoàn tất. Không dùng CI của dependency
thay CI packet. Backend/domain/API/schema/session implementation không thay đổi.

## Chưa đạt nghiệm thu toàn luồng

Chưa ghép #220/#221/#223/#224/#225: product UI Google selection/consent, đủ bảng,
editor/save/confirm và v2 export verification/DocumentsUI. Vì vậy chưa chạy full
picker→consent→202→edit/delete→save→reload→confirm→export/readback trên Android.
V1 full OCR end-to-end, API24, release và thiết bị thật chưa chạy lại. Google live
không chạy theo lựa chọn người dùng. Không có accuracy benchmark, cost estimate,
confidence hoặc evidence box tự tạo.

[Matrix và cách tái lập](../testing/android-google-227.md). Giữ #227/#100 OPEN;
packet phục vụ review/handoff, chưa là nghiệm thu main hoặc quyết định merge.
