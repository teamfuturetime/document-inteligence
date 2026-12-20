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

## Thực chạy ban đầu — head 618ad373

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

## Correction R257-01 — oracle mã HD10

Review phát hiện test chỉ so sánh hai mã với nhau nên `Missing == Missing` cũng PASS.
Đã thêm assertion từng hàng phải là `DocumentValue.Text("001")`, rồi mới kiểm trùng;
kiểm lại sau reprocess. Giữ các assertion row_id riêng, giảm dòng0/1000 và CAS/owner.
Fixture test-only thêm hai mode HD10 `missing-codes`/`wrong-codes`; negative native
control xác nhận response sai vẫn có hai giá trị bằng nhau nhưng bị oracle từ chối.
Các mode này không được chọn cho mẫu khác; không đổi production app/backend/contracts.

Trước sửa, method nguyên bản chạy trên fixture đổi cả hai mã HD10 thành null vẫn
**OK (1 test)**; SQLite lưu `[null,null]` cho cả upload/reprocess. Cùng mutation và
APK test mới: **1 failure đúng tại assertion giữ mã001**. Đây là expected mutation
rejection, không tính là một ca PASS hoặc một regression bất ngờ. Suite fixture
chuẩn sau sửa **3/3 native API36 arm64-v8a PASS**, gồm negative controls cho cả
missing và cùng sai999. Build/lint/instrumentation compile và **279/279 JVM PASS**.
Backend fixture mới **7/7 pytest PASS**, đối chiếu HTTP và SQLite raw/normalized codes.

Counters trên runtime sạch sau sửa: **9 POST=9 accepted,18 GET,11 simulated calls**;
hai uploads tăng thêm thuộc negative controls. SQLite10 documents/11 runs/7 revisions/
18 events (8 uploaded,1 reprocess_requested,7 processed,2 processing_failed).
Bốn run HD10 persisted lần lượt có hai cặp mã001 (upload/reprocess), một cặp null
và một cặp999 chủ động gây lỗi. Google/OCR false; không đọc expected/gold.

Head correction và CI mới ghi trên PR #257. Base vẫn là PR256; đây là branch/stack
verification, chưa là main integration. Không kế thừa CI618ad373 làm CI bản sửa;
không đổi trạng thái Draft hoặc kết luận thiếu full UI phía dưới.

## Chưa đạt nghiệm thu toàn luồng

Chưa ghép #220/#221/#223/#224/#225: product UI Google selection/consent, đủ bảng,
editor/save/confirm và v2 export verification/DocumentsUI. Vì vậy chưa chạy full
picker→consent→202→edit/delete→save→reload→confirm→export/readback trên Android.
V1 full OCR end-to-end, API24, release và thiết bị thật chưa chạy lại. Google live
không chạy theo lựa chọn người dùng. Không có accuracy benchmark, cost estimate,
confidence hoặc evidence box tự tạo.

[Matrix và cách tái lập](../testing/android-google-227.md). Giữ #227/#100 OPEN;
packet phục vụ review/handoff, chưa là nghiệm thu main hoặc quyết định merge.
