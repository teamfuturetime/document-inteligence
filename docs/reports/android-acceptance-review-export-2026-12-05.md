# Android integrated review/export acceptance — #100 / PR108

Source **b9202cf**, Git-clean trước execution, :app:clean trước build. Full debug/unsigned-release
APK, lintDebug/lintRelease, **74 JVM và87 native tests PASS,0fail/error/skip**. Sau full suite,
chạy riêng1ca UI font130% và probe process death ở cùng source sạch; không cộng vào87JUnit.
[Receipt source/APK/XML/log/model hashes](../evidence/android-acceptance-review-export-2026-12-05.json).

## Nguồn kế thừa

Giữ nguyên lịch sử105d28d6a3,10689fd779,107606069e và1100eef50d. #99 UI do Tuấn thực hiện;
#100 bổ sung acceptance, không tính inherited work là code100. Tích hợp correction111 từ
[PR112](https://github.com/teamfuturetime/document-inteligence/pull/112), source e3b7582/docs ad1d352,
để tránh khóa review sau DocumentsUI. Mọi production selection/upload blobs được so với107606069e
và giống hệt; #100 giữ R107-01 correction, không quay lại input boundary cũ của110.

## Evidence và kết quả

| Ca | Evidence thật / assertion |
| --- | --- |
| Photo Picker | NativeSystemPickerTest chọn MediaStore bằng picker hệ thống, assert development input SHA, UI raw upload→native OCR/status |
| Null/0/reload | NativeDocumentsUiTest bấm xóa seller qua dialog, save revision2, GET reload vẫn reviewed=true/null, machine không đổi; confirm bị chặn; restore seller và save0 revision3 |
| Manual409 | NativeReviewUiTest tạo concurrent-editor revision thật, UI so sánh/giữ draft, cần bấm Save mới; rotate/recreate giữ draft; confirm persisted revision |
| DocumentsUI | Nút export thật mở chooser; Back cancel không đổi snapshot/history; Save ghi file Downloads có đúng byte count/SHA/document/run/revision/data0; logout giữ file user đã lưu |
| Large text | Chạy lại NativeDocumentsUiTest với font_scale1.3 tại cùng source b9202cf, PASS1/0fail/0skip; restore đúng1.0 trong finally |
| Process death | Host thấy READY ở PID7046 với authenticated owner, selected URI, succeeded OCR và unsaved draft; force-stop; verify PID7138 có RAM state trống, không write replay; fingerprint/counts documents/runs/revisions/events trước/sau bằng nhau |
| Errors/ownership | Toàn bộ native session/upload/provider/strict JSON/CAS/foreign-owner404/no-replay và package offline/recovery regressions chạy lại; native vs controlled probes vẫn phân biệt trong source |

PID thực tế và toàn bộ assertions ở receipt là nguồn chuẩn; không lấy một PID mô tả thay cho
receipt. Process probe là2instrumentation processes do host điều phối, không phải Activity
recreation hoặc một JUnit test PASS giả sau runner bị kill. Stage prepare được kết thúc có chủ ý;
stage verify và unchanged read-only SQLite fingerprint chứng minh ca hoàn tất. Không tuyên bố
process death revoke session ở server hoặc bao phủ mọi in-flight unknown ACK.

## Môi trường và tái lập

macOS ARM64/Oracle JDK21.0.1/Gradle8.13/SDK36/AOSP API36 ARM64, dedicated ranchu AVD.
Hai fixture session18096/native18098 dùng runtime mới hoàn toàn. Tesseract5.5.2 và pinned
vie/eng SHA đã đối chiếu với model lock trong repository. Development hoa_don_007 SHA
`e3aedcd764f7466491623de17437031ecc532a67e0fea2f009a30fadd7898969`; không đọc gold/annotation,
fixture inference fallback, holdout, tuning hoặc accuracy. Generated synthetic provider-fault inputs
chỉ kiểm safety/timeout. Giữ nguyên disclosure input split correction lịch sử98 trong report cũ.

Từ android/, fixture theo [runbook99](../../android/docs/review-export-testing.md):

```sh
./gradlew :app:clean :app:assembleDebug :app:lintDebug :app:testDebugUnitTest \
  :app:connectedDebugAndroidTest :app:assembleRelease :app:lintRelease
```

[Probe process-death](../../android/docs/process-death-acceptance.md) cần cài debug/test APK cùng
source và gọi host driver với đúng AVD/ADB port/runtime. Runner mặc định delegate nguyên
AndroidJUnitRunner khi không truyền stage; full87 là regression của đường JUnit bình thường.
Font130% là automated scroll/control smoke, không phải TalkBack/accessibility conformance.

Portable Java8 core8groups, contracts29 và Python probe Ruff check/format PASS. APK debug/release
mới có INTERNET, không broad storage/test provider/asset/credential/probe trong main APK; compiled
release manifest/network config deny cleartext. Release unsigned, không signing/deployment.
SDK/APK/cache/runtime/SQLite/raw logs/XML ở ngoài Git; receipt chỉ hashes và synthetic identifiers.

## Review và integration còn pending

[PR108](https://github.com/teamfuturetime/document-inteligence/pull/108) cần Tuấn review độc lập;
[PR112](https://github.com/teamfuturetime/document-inteligence/pull/112) cũng cần Tuấn review.
#105 đã được Tuấn merge;107606069e từng được approve nhưng GitHub dismiss khi merge-base đổi,
cần re-review. #110 còn cần kế thừa correction107 và112, regression/re-review đúng head mới.
CI đúng final PR head được theo dõi trên PR, không dùng CI cũ để tuyên bố nguồn mới xanh.

Issue100/111 vẫn mở chờ độc lập review, Leader/main integration và nghiệm thu trạng thái tích hợp.
Không tự approve/resolve thread/merge main/đóng issue. Issue109 web Windows focus vẫn riêng;
green CI không phải fix109. Real-device/API24/camera/background upload/productionHTTPS/TalkBack/
OCR-quality/release acceptance nằm ngoài bằng chứng emulator này.
