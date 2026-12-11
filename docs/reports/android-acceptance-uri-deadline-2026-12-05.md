# Acceptance sau correction R107-01

congtri2103 có Codex hỗ trợ. Source Git-clean
`b4fff6cf4016b6923c7a246b1f4c5338803b75bb` tích hợp107 qua606069e, giữ nguyên authorship
của picker97 và selection P3 oracle fix của108.
[Receipt/source/APK hashes](../evidence/android-acceptance-uri-deadline-2026-12-05.json).

Clean build output: debug APK/lint, **43JVM/74native,0failures/errors/skips**, unsigned
release APK/lint PASS. Tám portableJava8 groups PASS. Production source hashes khớp
receipt107; không triển khai correction khác hoặc sửa backend/contracts/model/config.

Full native suite kiểm system Photo Picker thật/MediaStore URI grant/SHA rồi UI raw upload/
Tesseract/status; API explicit-null/save/reload/CAS409/confirmed persisted export/foreign404;
offline network denial và exact firewall restoration/read-only reconnect. Native OCR fixture
bắt đầu runtime mới, development hoa_don_007; blue PNG fault inputs chỉ là synthetic provider
fixtures, không annotation/gold/accuracy/tuning hoặc fixture OCR fallback.

Correction107 giữ production ViewModel ERROR/TIMEOUT khi provider vẫn held và không thêm
document sau release/worker retirement. Provider MIME/query/open/pipe read, signal và close,
bound2reads cho process, late descriptor/bytes và blocked cancellation listener đều có regression.
Controlled owned-work close/listener probes không được gọi là real cloud/provider behavior.
[Report R107-01](android-uri-deadline-2026-12-05.md) phân biệt đầy đủ red/green, resource budget,
prompt cancellation và giới hạn của provider không hợp tác.

APK mới: compiled release cleartext=false, INTERNET, không broad-storage permissions;
không test provider/image/control routes/credentials trong main APK. Môi trường AOSP API36
ARM64/macOS/Oracle JDK21.0.1; CI giữ Temurin21.0.10 và chỉ compile instrumentation.
SDK/cache/AVD/logs/DB/models/APK giữ ngoài Git; chỉ build unsigned release.

Lệnh từ android/ với hai backend test riêng18096/18098 theo upload runbook:

```sh
./gradlew --no-daemon :app:clean :app:assembleDebug :app:lintDebug \
  :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:assembleRelease :app:lintRelease
```

**108 vẫn Draft,100 chưa Done:**99 UI của Tuấn và native UI sửa/xóa/reload/manual409 compare/
confirm/export chưa tích hợp; API tests không thay UI acceptance. Tuấn phải re-review107
R107-01 trên head mới và review108 riêng; Leader giữ integration/merge/acceptance.
Không tự resolve/approve/merge/close, không real-device/API24/productionHTTPS/OCRquality/
signing/deployment claim. Historical552backend/Python không là rerun local mới của lượt này.
