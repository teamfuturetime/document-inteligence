# Android Google readiness #218 — 20/12/2026

Trí (`congtri2103`), có Codex hỗ trợ. [Issue #218](https://github.com/teamfuturetime/document-inteligence/issues/218),
[PR #248](https://github.com/teamfuturetime/document-inteligence/pull/248).
Base main `72139f67f76f0f0c2879edcbf4981b9f18e9ac97`. Runtime code/test và CI đúng
final head được ghi trên PR; không lấy kết quả head cũ làm final gate.

## Behavior và bàn giao

Probe giữ metadata Google và chỉ GET readiness/capabilities. Readiness 503 vẫn là
not ready; kiểu/key/status/giới hạn JSON được kiểm chặt. Backend v1 được thiếu cả
hai trường Google. OpenAPI cho phép thiếu từng trường riêng: metadata chưa đủ
được giữ nhưng chỉ chặn Google, không chặn Local. Local cần Tesseract/ocr_ready và
schema v1 đúng loại; Google chỉ hóa đơn v2, cần model và không có gemini_error.
Provider mode không được dùng để suy ra tên model. Fixture không mở provider.

`SessionUiState.providersFor` bổ sung owner/configured/verified/busy/issue gates;
đổi backend, 401 và callback cũ có regression. `UploadAdmission` bổ sung MIME/size.
UI và gateway hiện gọi LOCAL; Google-only không bật upload Local. Không thay
backend, generated contracts, session transport hoặc payload gửi ảnh.
[Interface cho #221/#222](../../android/docs/google-readiness.md).

## Fresh execution

Host macOS 13 ARM64, Oracle JDK **21.0.1**, Gradle **8.13**, SDK36/build-tools35.0.0,
emulator **36.1.9**, AVD API36 **arm64-v8a** dành riêng cho lượt này. Backend fixture
bind loopback port18186 với SQLite/runtime tạm và tài khoản synthetic. Không có
khóa Google thật, ảnh cá nhân hoặc inference. Runtime/APK/logs nằm ngoài Git.

```sh
android/gradlew -p android --offline --no-daemon \
  :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
```

Với JDK21/SDK/cache cấu hình riêng theo README: **BUILD SUCCESSFUL**,
**256 tests, 0 failures/errors/skips**. JVM gồm provider matrix
Local-only/Google-only/both/neither, schema/model/config errors, input boundaries,
session gating, 401 và đổi backend với response cũ đến muộn. Các assertion owner
revision/draft có sẵn được giữ, thêm kiểm Google trước/sau 401.

Android instrumentation trên APK debug và test APK vừa build, runner
`vn.edu.docintel.android.acceptance.AcceptanceTestRunner`, serial được chỉ định,
`proofBaseUrl=http://10.0.2.2:18186`: **35/35 PASS**.

| Nhóm | Ca | Loại bằng chứng |
| --- | --- | --- |
| BackendProbeTest | 8 | Android JsonReader, ApiTransport có kiểm soát, legacy/partial/Google-only/503/malformed, đúng hai GET |
| SessionJsonTest / SessionGatewayTest | 4 + 2 | Android codec, cookie/cancellation với transport có kiểm soát |
| SessionPanelTest | 3 | Compose với gateway có kiểm soát |
| NativeSessionProofTest / NativeLogoutCancellationTest | 5 + 1 | TCP Android–FastAPI, session/cookie/CSRF/Origin, owner/expiry/revocation/logout và SQLite synthetic |
| ProductHttpTest | 3 | HTTP connection double, Local admission, fixture/limits/Google-only rejection |
| UploadPanelTest | 5 | Compose, đổi loại/schema, Google-only không bật Local, mất verified session |
| AppShellTest | 4 | App shell/instrumented UI |

Native session assertion đối chiếu metadata/schema backend thực trả về, thay vì
coi các trường capabilities mới là giá trị mặc định bị bỏ qua. Size-limit test có
schema hợp lệ để chứng minh chính size gây từ chối. Không giảm assertion/deadline,
skip hoặc dùng fixture OCR thay model thật.

Fixture regression `backend/tests/test_android_session_profile.py`: **9/9 PASS**.
Backend contracts: **29 PASS**. Repository/diff checks được chạy sau tài liệu.
Các lần chạy mốc/repeat có overlap, không cộng thành số ca duy nhất mới.

## Correction R248-01

Review tại `586a04123bcca39b61684492a7b0b75c29eaf452` phát hiện admission cho
ảnh mới khóa cả GET sau ACK. Bản sửa tách `resumeEnabled` khỏi admission POST;
giữ verified session, busy/issue, context, owner/lease và no-replay. Callback retry
đọc lại session trước khi gọi ViewModel. Không đổi transport hoặc deadline.

Regression Compose + UploadViewModel dùng gateway/session có kiểm soát: PNG
2 MiB được ACK queued, pause, giới hạn giảm 5 xuống 1 MiB. Trước sửa, 2 ca chạy
có 1 lỗi đúng tại assertion resume enabled; đối chứng chưa ACK vẫn chặn POST.
Sau sửa, cả hai đạt, GET tăng từ 1 lên 2 và POST giữ đúng 1. Ca thứ ba giữ khóa
access/context/busy/canRetry, đồng thời cho GET khi ảnh mới không còn sẵn sàng.
Không coi gateway có kiểm soát là HTTP hoặc OCR thật.

Fresh sau sửa, cùng JDK/Gradle và API36 arm64-v8a: **256/256 JVM**, **38/38 native**
(35 ca cũ và 3 regression mới), debug/instrumentation APK và lintDebug đạt.
Sáu HTTP/auth/SQLite cases dùng fixture nguồn ảnh kế thừa session profile trên
loopback port18185; 32 ca còn lại là platform/decoder/controlled gateway/Compose.
Font 100%. Contracts/repository/diff và CI đúng commit sửa được ghi trên PR.
Chưa kiểm API24, thiết bị thật, release hay inference trong lượt correction.

## Giới hạn và trạng thái hiện hành

Google-only decoder dùng response kiểm soát đúng contract; sáu native HTTP cases
dùng backend session unconfigured, không phải Google API thật. Chưa chạy API24,
thiết bị vật lý, release APK, OCR/Tesseract thật, Google live, consent/picker thật
hoặc end-to-end hóa đơn v2. Những phần #219/#220/#221/#222 và acceptance #227 giữ
riêng. Đây là bằng chứng nhánh trước tích hợp, chưa là nghiệm thu main hoặc #100.

Font/auto-rotation/user-rotation trước và sau native giữ **1.0/1/0**. Emulator và
fixture của lượt này được dừng sau khi thu bằng chứng; không dừng ADB daemon dùng
chung. Reviewer Tuấn và quyết định tích hợp/nghiệm thu còn theo trạng thái PR/issue.
