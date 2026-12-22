# Native acceptance #100

Checkpoint 22/12/2026: [core E2E refresh và bàn giao](../../docs/reports/android-core-refresh-100-2026-12-22.md), [receipt](../../docs/evidence/android-core-refresh-100-2026-12-22.json): 457 JVM,25 native API36 ARM64 trên candidate đã ghép main b90ecb1c và process-death probe riêng PASS. Aggregate review/Leader #100 còn pending. Các checkpoint bên dưới là lịch sử theo source ghi rõ, không đại diện main hiện nay.

Owner congtri2103, Codex hỗ trợ. Reviewer: **Tuấn — tuanqtb123-creator**.
Branch `test/100-android-native-acceptance`, [PR108](https://github.com/teamfuturetime/document-inteligence/pull/108).

Evidence lịch sử, source Git-clean **8aeddbf**: clean debug/unsigned-release build/lint,
**78 JVM/88 native PASS,0fail/error/skip**. Cùng source:10vòng subset6ca PASS (actual DocumentsUI
và controlled STARTED/result), font130%2ca PASS/restore1.0. Stable6730ca5 chỉ thêm hai docs114:
actual host force-stop/new-PID probe PASS, backend fingerprint/counts không đổi, source/APK giống8aeddbf.
[Report hiện tại](../../docs/reports/android-acceptance-export-result-2026-12-06.md) và
[receipt source/APK/XML/model/log](../../docs/evidence/android-acceptance-export-result-2026-12-06.json).
Không cộng probe/focused60+2executions vào88JUnit; historical intermittent failures và phạm vi
finite-sample evidence được giữ rõ trong report.

## Nguồn kế thừa và matrix

Main105 /106ccaa5d9 /107d88dbe7 /110ff8ffa0 /114132ae86, giữ nguyên tác giả/lịch sử.
UI99 của Tuấn được ghép vào acceptance;112 đã nằm trong110.114 bổ sung pause/refresh callback
và RESUMED gate với controlled RED/GREEN; fresh owner/revision verification trước write duy nhất.
Production selection/upload giữ R107-01. Backend domain/API/auth/schema/model/default/workflow không đổi.

| Luồng | Bằng chứng trong suite |
| --- | --- |
| Config/login/expired/revoked/owner | #96 native backend/session và UI tests |
| System Photo Picker→raw upload→native OCR/status | NativeSystemPickerTest: MediaStore, system picker, URI SHA và actual backend |
| UI delete/null/save/reload/0 | NativeDocumentsUiTest: dialog→persisted null, machine unchanged, invalid confirm blocked, restore/0 save |
| UI manual409/rotation/recreate/confirm | NativeReviewUiTest: concurrent backend editor, manual comparison rồi explicit save; output provider riêng |
| System DocumentsUI cancel/save | NativeDocumentsUiTest: actual chooser, cancel history unchanged, file bytes/SHA/identity/revision0, logout retention |
| Offline/reconnect/no replay | NativeOfflineRecoveryTest: real per-package network denial, exact firewall restoration/read-only recovery |
| Result trước RESUME | NativeExportResultTest: controlled STARTED/result provider; real session verify hoàn tất nhưng không export tới RESUMED; không thay actual DocumentsUI |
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

## Checkpoint tích hợp ngày 10/12/2026

PR107 đã merge tại `28f968e27adf6c1cc16ac5d632727d1ccaa18c10`; PR110 đã merge tại
`20b6c296e88a02d9664baf07bfbd40b807584ebe`, gồm correction112/114 đã được review.
Main được đối chiếu ở `37408b3e33d38808287ecde40fbff80d43d48db4`.
Session implementation đã được kế thừa dù PR106 riêng còn mở; không làm lại phần này.

Fresh execution tại Git-clean `c0d7bc8`: clean build/lint,78JVM/88native PASS,0fail/error/skip;
host process-death probe riêng PASS, new PID và backend counts/fingerprint giữ nguyên.
[Report10/12 và giới hạn](../../docs/reports/android-integration-refresh-2026-12-10.md) cùng
receipt giữ exact source/APK/XML/log hashes và setup failure đầu; không cộng probe vào88.
Stress/font lịch sử phía trên chưa chạy lại; không chuyển branch PASS thành main acceptance.

PR108 đã nhận main bằng merge giữ lịch sử, Android source không đổi so với head141f756.
Phần còn lại: Tuấn review head mới, Leader quyết định tích hợp108; Trí chạy packet session/
recovery [#121](https://github.com/teamfuturetime/document-inteligence/issues/121), review packet UI
[#122](https://github.com/teamfuturetime/document-inteligence/issues/122) của Tuấn rồi tổng hợp100.
Gate121 vẫn cần source/runner/process-death driver của108 trên main. Kết quả kiểm thử trên
nhánh và counts lịch sử bên trên không thay các packet đó. Không tự đánh dấu Done/đóng issue,
approve own PR, resolve thread hoặc merge main khi local tests pass.

Lịch sử: [review UI74/87](../../docs/reports/android-acceptance-review-export-2026-12-05.md),
[URI deadline43/74](../../docs/reports/android-acceptance-uri-deadline-2026-12-05.md),
[logout43/65](../../docs/reports/android-acceptance-logout-correction-2026-12-05.md),
[initial36/64](../../docs/reports/android-acceptance-native-2026-12-05.md). Các số cũ không đại diện
source hiện tại; disclosure input split correction của98 và failed local artifacts vẫn được giữ.
