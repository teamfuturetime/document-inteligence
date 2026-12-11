# Android acceptance sau correction R106-01

congtri2103 có Codex hỗ trợ. Source Git-clean
`3812f7ec5014f0ae4c2ae085a9df97e96acd512e` tích hợp PR106 correction qua PR107;
giữ picker authorship của Tuấn và P3 late-selection oracle correction của108.
[Receipt/source và APK hashes](../evidence/android-acceptance-logout-correction-2026-12-05.json).

## Kết quả chạy lại

Clean app build output, debug APK/lint, JVM, full native suite và unsigned release APK/lint
đều PASS. **43JVM/65native,0failures/errors/skips** trên AOSP API36 ARM64/macOS/JDK21.0.1.
Tám nhóm portable Java8 với assertions và strict javac PASS. Repository checker PASS
(134Markdown trước report này). Không hạ gate hoặc đổi backend production/contracts.

Full native suite giữ system Photo Picker UI → granted URI/SHA → UI raw upload → native
Tesseract/status; API explicit-null/save/reload/stale409/confirm/persisted export/foreign404;
offline firewall deny và exact restoration/read-only reconnect. Runtime OCR mới hoàn toàn,
chỉ dùng manifest-verified development hoa_don_007, không đọc annotation/gold hoặc đo accuracy.
Fixture session khác trên18096 vẫn là synthetic auth/SQLite, không OCR hoặc dữ liệu thật.

Correction thêm native controlled-IO logout/background/resume regression: local session
không trở lại khi logout chưa dispatch. Bảy JVM checks mới gồm main-launch cancellation và
sáu snapshot/generation invariants. Upload lease regression xác minh authorization đã stale
ngay tại logout intent và old401 không xóa beta login. Delivery vẫn cancellable, không replay.
[Chi tiết red/green ở96](android-logout-cancellation-2026-12-05.md) phân biệt native TCP,
controlled scheduler và portable doubles; không dùng review của người khác như author tests.

Kiểm APK mới: compiled release network security cleartext=false, INTERNET có mặt, không
broad-storage permissions. Debug/release APK không chứa test image/provider/control route/
test credentials. Chỉ build unsigned release, chưa signing hoặc deployment. Model/backend/
pipeline production configuration không đổi; provenance model/toolchain cũ vẫn là lịch sử,
APK hashes mới nằm trong receipt này.

## Tái lập và giới hạn

Chạy hai fixture theo android/docs/upload-status.md với runtime mới; AVD riêng API36.
SDK/cache/AVD/logs/APK/DB/models nằm ngoài Git. Lệnh tại android/:

```sh
./gradlew --no-daemon :app:clean :app:assembleDebug :app:lintDebug \
  :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:assembleRelease :app:lintRelease
```

CI pin JDK21.0.10 và chỉ compile instrumentation, không thay65native execution.
Backend/pipeline552PASS là evidence lịch sử98; không nhận là full Python suite mới của lượt này.

**PR108 vẫn Draft và100 chưa Done:** thiếu UI99 của Tuấn và native UI sửa/xóa/reload/
manual409 comparison/confirm/export, integration và independent review/Leader acceptance.
Tuấn cần re-review106 R106-01 và review riêng actual heads107/108; tác giả không tự resolve,
approve, merge hoặc đóng issue. Không claim real-device/API24/screen-reader/production HTTPS
hoặc OCR quality. Canceled-before-send bảo đảm xóa local, không khẳng định server đã revoke.
