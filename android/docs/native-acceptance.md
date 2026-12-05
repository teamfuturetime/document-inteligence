# Native acceptance #100

Owner congtri2103, Codex hỗ trợ. Reviewer: **Tuấn — tuanqtb123-creator**.
Branch `test/100-android-native-acceptance`, [PR108](https://github.com/teamfuturetime/document-inteligence/pull/108).

Source Git-clean **b9202cf**: :app:clean rồi debug/unsigned-release build/lint,
**74 JVM/87 native PASS,0fail/error/skip**. Cùng source sạch: focused UI font130% PASS1,
restore1.0; actual host force-stop/new-PID probe PASS, backend fingerprint/counts không đổi.
[Report hiện tại](../../docs/reports/android-acceptance-review-export-2026-12-05.md) và
[receipt source/APK/XML/model/log](../../docs/evidence/android-acceptance-review-export-2026-12-05.json).
Không cộng probe process death hoặc lần focused vào87JUnit.

## Nguồn kế thừa và matrix

105d28d6a3 /10689fd779 /107606069e /1100eef50d /112ad1d352, giữ nguyên tác giả/lịch sử.
UI99 của Tuấn được ghép nguyên vào acceptance; correction111 phục hồi review sau DocumentsUI.
Production selection/upload blobs giống107606069e, giữ R107-01 thay vì boundary cũ của110.
Backend domain/API/auth/schema/model/default/workflow không đổi.

| Luồng | Bằng chứng trong suite |
| --- | --- |
| Config/login/expired/revoked/owner | #96 native backend/session và UI tests |
| System Photo Picker→raw upload→native OCR/status | NativeSystemPickerTest: MediaStore, system picker, URI SHA và actual backend |
| UI delete/null/save/reload/0 | NativeDocumentsUiTest: dialog→persisted null, machine unchanged, invalid confirm blocked, restore/0 save |
| UI manual409/rotation/recreate/confirm | NativeReviewUiTest: concurrent backend editor, manual comparison rồi explicit save; output provider riêng |
| System DocumentsUI cancel/save | NativeDocumentsUiTest: actual chooser, cancel history unchanged, file bytes/SHA/identity/revision0, logout retention |
| Offline/reconnect/no replay | NativeOfflineRecoveryTest: real per-package network denial, exact firewall restoration/read-only recovery |
| Host process death | [Opt-in runner/driver](process-death-acceptance.md): READY→force-stop→new PID, empty RAM và unchanged read-only backend fingerprint |
| Provider timeout/cancel/quarantine | NativeUploadDeadlineTest và input/ownership tests; controlled callback probes tách với actual provider |

Không gọi injected Content URI là system picker, test-provider output là DocumentsUI, mock là
native hoặc automated UiAutomation là human/manual QA. Actual picker và DocumentsUI là hai
ca riêng, không tuyên bố một human đi toàn luồng trong một lần. Development007/synthetic faults
không đọc gold/annotation hoặc đo accuracy. API24/real device/camera/background upload/
TalkBack/productionHTTPS/signing/quality candidate không thuộc evidence này.

## Tái lập và bàn giao

Hai fixture session18096/native18098 với runtime mới theo [runbook99](review-export-testing.md),
Tesseract thật và model hashes đúng [lock](../../pipeline/src/document_pipeline/resources/tessdata-lock.json).
JDK21/SDK36/Gradle8.13/AOSP API36 ARM64. Từ android/:

```sh
ANDROID_SERIAL='<own-emulator>' ./gradlew :app:clean \
  :app:assembleDebug :app:lintDebug :app:testDebugUnitTest \
  :app:connectedDebugAndroidTest :app:assembleRelease :app:lintRelease
```

Missing fixture phải fail, không assume/skip/fallback. Runner bình thường delegate nguyên
AndroidJUnitRunner; process-death probe chỉ bật bằng stage explicit trong host driver.
SDK/APK/cache/runtime/SQLite/raw logs/XML ngoài Git. CI hiện compile instrumentation,
không chạy emulator; exact-head CI được ghi riêng trên PR.

#100 còn chờ **Tuấn independent review108/112**, re-review107 sau merge-base changed,
110 nhận107+112 rồi được review lại, và Leader/main integration/acceptance. Không tự đánh dấu
Done/đóng issue, approve own PR, resolve thread hoặc merge main khi local tests pass.

Lịch sử trước review UI: [URI deadline43JVM/74native](../../docs/reports/android-acceptance-uri-deadline-2026-12-05.md),
[logout correction43/65](../../docs/reports/android-acceptance-logout-correction-2026-12-05.md),
[initial36/64](../../docs/reports/android-acceptance-native-2026-12-05.md). Các số cũ không đại diện
source hiện tại; disclosure input split correction của98 vẫn được giữ trong report lịch sử.
