# Native acceptance #100

Owner congtri2103, Codex hỗ trợ. Reviewer: **Tuấn — tuanqtb123-creator**.

Correction R107-01 kế thừa từ107: source sạchb4fff6c, clean debug/release build/lint,
**43JVM/74native PASS**. [Report hiện tại](../../docs/reports/android-acceptance-uri-deadline-2026-12-05.md)
và [receipt hiện tại](../../docs/evidence/android-acceptance-uri-deadline-2026-12-05.json).
Các số43/65 và36/64 bên dưới là lịch sử trước URI deadline correction;100 vẫn chờ99 UI/review.

Correction R106-01 đã được ghép từ106 qua107 và chạy lại trên source sạch3812f7e:
**43JVM/65native PASS**, clean debug/release build/lint PASS. Xem
[report mới](../../docs/reports/android-acceptance-logout-correction-2026-12-05.md)
và [receipt mới](../../docs/evidence/android-acceptance-logout-correction-2026-12-05.json).
Các số36/64 bên dưới là evidence lịch sử trước correction;100 vẫn chờ UI99/review.

Branch `test/100-android-native-acceptance` kế thừa #98 và các dependencies #96/#97.
Backend domain/OpenAPI giữ nguyên; chỉ thêm native test harness/runbook/evidence.

## Các mốc

1. Ghi matrix/dependencies → repository checks; #96/#98 native proof đã có.
2. Native API harness → real Android TCP/session/CSRF, bounded bodies/no redirects/replay.
3. URI→native OCR→explicit-null save/reload→409→valid persisted confirm/export → native checks.
4. Foreign-owner read/write/export, logout/revoke và stale state → real backend/SQLite.
5. System picker synthetic và offline/reconnect → AVD riêng; không tác động thiết bị thật.
6. Clean checkout build/regression + evidence/handoff → rõ SHA/toolchain/backend/model hashes.

## Acceptance matrix và pending

| Luồng | Bằng chứng cần có |
| --- | --- |
| Config/login/session/expired/revoked/owner | #96 native tests và #100 regression |
| System picker→raw upload202→native OCR/status | Picker UI và #98 native chain |
| Explicit-null review/save/reload/409 | #100 native API checks; UI phụ thuộc #99 |
| Persisted confirm/export, owner isolation | #100 native API checks; UI phụ thuộc #99 |
| Offline/reconnect và no write replay | AVD network control + native session recovery |
| Checkout sạch/build/pins/results | Source SHA, fresh build output và XML receipts |
| Independent review/Leader integration | Tuấn review, CI đúng head; chưa tự đóng issue |

**Chưa hoàn tất toàn bộ #100:** #99 review/export UI do Tuấn sở hữu và hiện chưa có PR tích hợp.
API tests không thay thao tác chỉnh sửa/xóa/đối chiếu409/confirm/export trên UI thật.
Không implement #99 thay Tuấn hoặc gọi workflow/API pass là quality/candidate acceptance.
Chỉ development synthetic sample; không đọc annotations trong inference hoặc điều chỉnh OCR.

## Kết quả đã chạy 05/12

Source sạch `f5a627e`: clean app build output rồi debug/release build/lint, 36 JVM và64 native
tests PASS, zero failures/errors/skips. [Report](../../docs/reports/android-acceptance-native-2026-12-05.md)
và [source-hash/XML receipt](../../docs/evidence/android-acceptance-native-2026-12-05.json).

System picker test seed development PNG vào MediaStore của AVD riêng, chọn bằng picker hệ thống,
assert SHA256 của URI grant rồi UI raw upload→real Tesseract→result. Không dùng test-provider URI
cho ca này; các ca provider injection của #97/#98 vẫn được phân biệt.

Native API test lưu total_amount reviewed=true/value=null, reload giữ null và machine prediction
không đổi; invalid confirm422, stale save409 không tăng revision; sửa đủ fields từ ảnh synthetic,
confirm persisted revision và export cùng document/run/revision; foreign owner read/write/export404.
Các giá trị review chỉ được gửi sau OCR; không input gold/annotation vào inference hoặc chấm accuracy.

Offline test chỉ chạy trên dedicated API36 ranchu AVD, bật deny rule cho package app rồi gọi refresh:
UI verified owner bị ẩn khi network request thất bại; restore chính xác chain/package state trong
finally, refresh lấy lại đúng owner và document count không tăng. Đây là real package network denial,
không phải mock exception, radio-off test hoặc evidence trên điện thoại thật.

Finding P3 từ review #105 đã sửa trong nhánh #100: observer đợi completion của cả parent selection
launch (gồm main continuation), không chỉ latch trong source. Targeted4 và full64 native PASS.

## Tái lập

Khởi động hai fixture session18096/native18098 theo [runbook #98](upload-status.md), dùng runtime mới.
Chọn AVD riêng API36 ARM64 với SDK/JDK/Gradle theo Android README; không dùng dữ liệu/thiết bị thật.

```sh
cd android
ANDROID_SERIAL='<task-emulator>' ./gradlew --no-daemon :app:clean \
  :app:assembleDebug :app:lintDebug :app:testDebugUnitTest \
  :app:connectedDebugAndroidTest :app:assembleRelease :app:lintRelease
```

Không có assume/skip để làm xanh khi thiếu backend; suite sẽ fail nếu fixture không chạy.
Network control case guard dedicated emulator/API36 và luôn khôi phục trạng thái trước test.
App/test APK, SDK/cache/AVD/backend runtime và raw logs/XML giữ ngoài Git. CI Android hiện chỉ
compile instrumented tests; 64-test execution là local native evidence riêng.

Để đóng #100 còn cần Tuấn bàn giao #99, ghép UI rồi chạy đúng các ca UI sửa/xóa, reload, đối chiếu409,
confirm/export. Mở Draft PR cho bằng chứng hiện có; **chưa đánh dấu toàn bộ acceptance hoàn tất**.
