# Android review resume — #111 / PR112

Source `e3b7582`, development base PR110 `0eef50d`; correction chỉ3files, không tính lại
inherited99/session/picker work. [Receipt](../evidence/android-review-resume-2026-12-05.json)
ghi source/APK/log hashes, XML counts và môi trường. Refs #111 #100; chưa đóng issue.

## Lỗi P2 và correction

Native UI login → development invoice raw upload/native OCR → edit0/save revision2 → confirm →
Lưu JSON từ backend → Back hủy system DocumentsUI. Production110 không đổi tái hiện session
verified/owner=true, upload=SUCCEEDED, snapshot tồn tại nhưng review.accessVerified=false,
busy=false sau15s. Các controls review bị khóa dù app foreground.

ON_STOP pause model. Trong stopped composition, session verified=false→true có thể gộp trước
recomposition, nên LaunchedEffect(key,verified) không chạy lại. Effect nay theo thêm model access
gate: chỉ bind/read khi session owner đã verified, vẫn giữ synchronous owner/document UI gate.
Không bỏ lease/revision/status guards hoặc tự retry save/confirm/export.

## Kiểm chứng

Confirmed RED giữ production110 và fail đúng locked-state assertion. Sau correction, real
DocumentsUI cancel/save GREEN: cancel không đổi snapshot/revision/history, Save ghi đúng raw
server byte count/SHA/document/run/revision/data0, logout không xóa file user đã chọn lưu.
Test harness history helper được kế thừa nguyên từ acceptance100. Các lần dựng harness đầu
đã sửa API path và nhận diện Back/Save hệ thống; không tính lỗi harness là lỗi sản phẩm.
RED xảy ra sau Back chuẩn, trước thao tác Save; final GREEN nhận diện Save bằng accessibility
và giữ nguyên assertions. Không báo software mutation hoặc human thao tác chooser.

Fresh clean run tại Git-clean e3b7582: **74 JVM/75 instrumented PASS,0fail/error/skip**,
debug/unsigned-release APK và lintDebug/lintRelease PASS. Từ android/:

```sh
./gradlew :app:clean :app:assembleDebug :app:lintDebug :app:testDebugUnitTest \
  :app:connectedDebugAndroidTest :app:assembleRelease :app:lintRelease
```

Native fixture session18096/native18098 trên loopback theo [runbook99](../../android/docs/review-export-testing.md).
AOSP API36 ARM64/macOS/Oracle21.0.1; Tesseract5.5.2 và pinned vie/eng, development hoa_don_007
SHA e3aedcd764f7466491623de17437031ecc532a67e0fea2f009a30fadd7898969. Không gold/holdout,
fixture inference fallback, OCR tuning hoặc accuracy claim. CI giữ pins21.0.10 riêng và chỉ
compile instrumentation; actual native execution ở đây là local evidence.

## Dependency và bàn giao

[PR112](https://github.com/teamfuturetime/document-inteligence/pull/112) base là nhánh110,
để Tuấn review correction độc lập, không sửa feature branch của Tuấn. Nhánh này vẫn kế thừa
input boundary cũ của110; không tuyên bố R107-01 đã sửa ở đây. #107606069e cần tích hợp/review
riêng; #108 acceptance đã kế thừa cả107 và111. Approval107 bị dismiss khi merge-base đổi sau
Tuấn merge105; approval cũ là evidence lịch sử, không thay review mới.

Không merge main/resolve reviewer thread/đóng issue. Full100 acceptance, independent reviewer
và Leader integration còn riêng. API24/fallback, thiết bị thật, TalkBack, productionHTTPS,
release signing và OCR-quality acceptance chưa chạy trong ca này.
