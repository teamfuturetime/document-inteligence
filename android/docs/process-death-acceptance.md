# Process-death acceptance — #100

Đây là probe tự động trên AVD API36 riêng, không phải human/manual QA hoặc thiết bị thật.
Hai instrumentation processes được ngăn cách bằng host `am force-stop`, không dùng Activity
recreation để giả lập process death. Chỉ chạy với disposable native fixture trong
[runbook review/export](review-export-testing.md), accounts synthetic và development invoice007.
Không đọc gold/annotation, thay backend hoặc đo accuracy.

Probe opt-in nằm hoàn toàn trong test APK. AcceptanceTestRunner kế thừa AndroidJUnitRunner,
gọi nguyên runner chuẩn khi không truyền stage; Gradle connected suite vẫn chạy JUnit bình thường.
Stage `prepare` dùng app ViewModels và gateway thật:
verify session, login, đọc URI provider test, raw upload/native OCR, chờ persisted snapshot rồi
tạo draft seller chưa save. Host chỉ force-stop sau receipt `READY`, xác nhận PID còn đúng và
chụp fingerprint read-only của documents/runs/revisions/events trong SQLite fixture.

Stage `verify` chạy ở PID mới: session/configuration trở về defaults, không client/cookie owner
đang dùng, selection trống, không upload result/retry, không review snapshot/draft/comparison
hoặc export khả dụng. Host đối chiếu fingerprint và số hàng trước/sau để bắt write replay,
giữ receipt ngoài Git. Probe không tuyên bố process death revoke session ở backend: server
session có thể tồn tại tới TTL/revocation riêng, đúng thiết kế session trong RAM.

Từ repo root, sau khi boot AVD riêng và khởi động fixture18098 bằng runtime mới:

```sh
cd android
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb -s '<own-emulator>' install -r app/build/outputs/apk/debug/app-debug.apk
adb -s '<own-emulator>' install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
python tools/verify_process_death.py \
  --adb '<sdk>/platform-tools/adb' --serial '<own-emulator>' \
  --adb-port 5037 --avd '<explicit-disposable-avd-name>' \
  --runtime '<same-disposable-native-fixture-runtime>' \
  --evidence '<ignored-runtime>/process-death.json'
```

Chọn đúng ADB server port của AVD; script kiểm tra serial emulator, tên AVD, ranchu và API36
trước khi force-stop package `vn.edu.docintel.android`. Không dùng backend/database hoặc thiết
bị có dữ liệu người dùng. Script không cài/xóa app, không thay settings/network và không đổi DB.
App/debug test APK cần cài cùng source; không chạy Gradle connected suite đồng thời trên AVD này.

Runner `prepare` bị host kết thúc có chủ ý: output crash/termination không phải một JUnit PASS.
Receipt `VERIFIED` và backend fingerprint mới là evidence của ca này; không cộng probe vào
số instrumented JUnit tests. Nếu không thấy READY trong120s hoặc host không kill trong60s sau
READY thì probe fail, không skip/fallback. Native setup dùng provider URI có kiểm soát, không
thay cho bằng chứng system Photo Picker/DocumentsUI trong các acceptance tests khác.
