# Android acceptance sau export-result correction — #100 / PR108

Source **8aeddbf24fde48deaa6a8171cbaf70bb40ab7f0f**, Git-clean: clean debug/unsigned-release
assemble/lint, **78 JVM/88 native PASS,0failure/error/skip**. Source includes114132ae86;
6730ca5 chỉ merge hai tài liệu114. [Receipt hashes/APK/XML/model/stress/probe](../evidence/android-acceptance-export-result-2026-12-06.json).
Source/APK/test counts này thay cho receipt74/87 của b9202cf và00c7d1a; không ghi đè evidence cũ.
Refs #100 #111, chưa đóng issue hoặc gọi main acceptance Done.

## Sửa đổi và nguồn kế thừa

Giữ lịch sử/tác giả của main105,106ccaa5d9,107d88dbe7,110ff8ffa0 và114132ae86.
Hai production files ReviewViewModel/ReviewWorkspace giống114: result callback pause rồi yêu cầu
session refresh, giữ destination pending; chỉ RESUMED + verified owner mới fresh-read và export.
[Controlled red/green](android-export-result-2026-12-06.md) chứng minh callback trước RESUME và
session verification hoàn tất khi STARTED; không thay expected, nới deadline hoặc retry writes.
Draft RAM/rotation, CAS/manual409, explicit-null/0 và no-replay guards được giữ.

NativeDocumentsUiTest giữ UI xóa seller→save→reload reviewed null revision2, machine prediction
không đổi, invalid confirm bị chặn; restore seller và0→save revision3. Actual DocumentsUI cancel
không tăng history; Save ghi đúng backend bytes/SHA/document/run/revision/data0, logout giữ file.
Chỉ thêm context chẩn đoán an toàn khi timeout rồi rethrow; không credential/payload, polling100ms,
assertions và deadline20s giữ nguyên. NativeExportResultTest là ca controlled Activity STARTED/
result provider riêng, không được gọi là actual chooser hoặc human QA.

Backend/auth/API/domain/schema/model/default/permissions/pins/workflow không đổi. Production
selection/upload giống107; correction R106-01/R107-01 không bị mất khi ghép UI99.

## Kiểm chứng

| Kiểm tra | Kết quả và phạm vi |
| --- | --- |
| Clean build/lint | Debug + unsigned release PASS; lint không baseline/suppress mới |
| JVM đầy đủ | 78 PASS,0failure/error/skip; gồm4export-result regressions và core bridge |
| Native đầy đủ | 88 PASS,0failure/error/skip; real session/upload/OCR/review/provider/owner/rotation/null/CAS/offline tests |
| Stress actual UI | 10lần chạy độc lập trên cùng Git-clean8aeddbf, mỗi lần6ca: AppShell4 + actual DocumentsUI1 + controlled STARTED/result1; tổng60executions PASS,0retry |
| Font130% | Hai ca DocumentsUI/result PASS, font được restore1.0; không cộng2vào88 |
| Process death | Stable clean6730ca5, Android/backend/pipeline blobs giống8aeddbf, cùng APK: READY→host force-stop→PID mới VERIFIED; session/selection/upload/draft/export RAM trống, DB fingerprint/counts không đổi |
| Portable core/contracts | Java8 target8groups PASS; generated contracts --check29 PASS |
| APK/model | INTERNET hiện diện, không broad storage/test providers/runner/credentials/invoice trong main APK; release cleartext false, debug chỉ loopback; actual vie/eng hashes đúng lock, Tesseract5.5.2 |

Stress archives có10JUnit timestamps khác nhau; connected task thực thi mỗi vòng, không sử dụng
cached test receipt. 60 là số lần thực thi subset, không là60test độc lập thêm hoặc reliability metric.
Không skip, tự retry khi fail hoặc đổi nguồn trong stress. Full88XML được snapshot trước focused
runs để không lấy kết quả subset thay cho suite. Process probe không tính vào JUnit: prepare runner
bị host kill có chủ ý; server session không được claim revoked. Lần probe đầu PASS trùng thời điểm
merge hai docs được giữ riêng; receipt chốt dùng lần stable-source sau đó.

Font invocation đầu dùng sai fully qualified package và chỉ có class-loading initializationError,
chưa chạy test methods; sửa lệnh chọn test rồi2ca PASS, giữ cả hai logs. Core invocation đầu thiếu
--output; invocation đúng pass8groups. Optional pytest command trỏ tên file không tồn tại nên không
có test nào chạy, không tính PASS; không có claim full backend pytest local. Exact-head Product CI
và Android CI được xác minh riêng trên PR; Android CI compile instrumentation, không chạy emulator.

## Môi trường và giới hạn

macOS ARM64 / Oracle JDK21.0.1 / Gradle8.13 / SDK36 / dedicated AOSP API36 ARM64.
Disposable fixtures18096/18098 theo [runbook99](../../android/docs/review-export-testing.md),
SQLite thật, Tesseract5.5.2 và pinned models. Development hoa_don_007 inputSHA trong receipt;
không gold/annotation/holdout, fixture inference fallback, tuning hoặc accuracy claim.

Historical85/87 có SystemUI ANR overlay;86/87 có Save20s timeout/zero-byte file nhưng không
có event trace. Callback/resume defect được chứng minh độc lập và sửa; không đủ căn cứ gọi nó
là nguyên nhân duy nhất của mọi timeout cũ hoặc patch sửa SystemUI ANR. Giữ failed artifacts;
full88 +10vòng +font PASS là evidence hữu hạn, không bảo đảm mọi emulator/provider đều ổn định.
API24/real device/TalkBack/productionHTTPS/signing/camera/background upload/quality không được claim.

## Tái lập và review

[Native acceptance matrix/runbook](../../android/docs/native-acceptance.md),
[host process-death probe](../../android/docs/process-death-acceptance.md).

```sh
./android/gradlew -p android :app:clean :app:assembleDebug :app:lintDebug \
  :app:testDebugUnitTest :app:assembleRelease :app:lintRelease
./android/gradlew -p android :app:connectedDebugAndroidTest
./android/gradlew -p android :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=vn.edu.docintel.android.AppShellTest,vn.edu.docintel.android.acceptance.NativeDocumentsUiTest,vn.edu.docintel.android.acceptance.NativeExportResultTest
python scripts/check_android_core.py --output '<new-ignored-runtime>/core.json'
python scripts/generate_contracts.py --check
```

Tuấn (**tuanqtb123-creator**) review106/107/108/114.114 base feature110 cần được review/tích hợp
vào nhánh99 rồi110 được review lại đúng head; review Request Changes ởff8ffa0 vẫn có hiệu lực.
108 chứa correction để review acceptance độc lập, không thay approval114 hoặc nhận việc thay Tuấn.
Leader (**canhtungdz**) chốt thứ tự/main integration. Không self-approve, resolve thread, đóng
issue hoặc merge main. CI final-head URLs ghi ở PR108; không dùng xanh old00c7d1a làm proof mới.
