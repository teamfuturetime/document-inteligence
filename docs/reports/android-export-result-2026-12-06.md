# Export result và resume verification — #111 / PR114

Source **132ae86**, Git-clean, base110 **ff8ffa0**. Clean debug/unsigned-release build/lint,
**78 JVM/85 native PASS,0failure/error/skip**. [Receipt source/APK/log/XML hashes](../evidence/android-export-result-2026-12-06.json).
Report không cộng các lần focused/mutation vào full-suite counts. Refs #111 #100, chưa đóng issue.

## Vấn đề đã chứng minh

Android cho phép activity result về trước ON_RESUME, kể cả khi Activity chỉ PAUSE mà không STOP.
Nguồn [Activity API](https://developer.android.com/reference/android/app/Activity#onActivityResult(int,int,android.content.Intent))
và [Lifecycle Compose](https://developer.android.com/topic/libraries/architecture/lifecycle).
SessionPanel xác minh phiên ở ON_RESUME; callback exportTo cũ có thể bắt đầu EXPORT trước lần
xác minh đó. Coordinator pause làm job bị hủy và ticket đã consume bị mất, destination không
được dùng sau khi owner đã verify lại. Controlled regression trên production ff8ffa0 RED:
expected1write sau fresh bind/read nhưng0; không sửa expected hoặc tăngtimeout.

Đây là một defect ordering được tái hiện. Native timeout20s lịch sử không có event trace, nên
không kết luận nó chỉ có nguyên nhân này hoặc mọi nguồn intermittence đều đã loại trừ. Screenshot
SystemUI ANR trong lượt cũ là evidence môi trường riêng, không gọi patch này là fix SystemUI.

## Correction và red/green

Callback mới acceptExportResult pause model trước session refresh rồi giữ destination pending.
Workspace quan sát Lifecycle state và chỉ bind/read/display review khi RESUMED, owner verified
và context key hiện hành. Session có thể verify xong khi STARTED; việc đó chưa mở export gate.
Sau RESUME, fresh read kiểm owner/document/run/input/revision/status rồi ghi một lần. Ticket bị
consume khi bắt đầu export, read-only refresh hoặc callback trùng không replay, cancel/stale
owner/revision không ghi. Draft vẫn ở RAM; unknown save/confirm ACK giữ comparison guards.

- 4JVM cases GREEN; bỏ pause tạm thời khiến2case RED (lost destination và stale revision),
  đã restore trước final source. Đây là negative mutation, không là một PASS.
- NativeExportResultTest dùng ActivityScenario STARTED (PAUSE withoutSTOP), real app SessionPanel/
  Workspace/backend/SQLite/Tesseract và test-provider URI. Callback-only correction còn RED vì
  review gate mở trước RESUME. Thêm RESUMED gate GREEN: paused history không đổi, sau resume
  file có đúng bytes/hash/document/revision/data0, read-only refresh không replay.
- NativeDocumentsUiTest vẫn mở actual system DocumentsUI, cancel/save/SHA/logout retention.
  Focused2native PASS trước commit; full85 sau commit gồm cả hai, cộng các regression cũ.
- Full suite giữ NativeReviewUiTest rotation/recreate/manual409/explicit save/confirm và owner/
  input-provider/session/no-replay regressions. Không dùng controlled result URI làm system
  chooser/human proof; native setup qua VM khác thao tác UI/human.

Không đổi SessionClient/auth/backend/domain/API/schema/pins/model/default/permissions/workflow.
Chỉ2production Kotlin files và2regression files. Không nới timeout, retry/skip hoặc suppressassertions.

## Tái lập

Fixture mới session18096/native18098 theo [runbook99](../../android/docs/review-export-testing.md),
Tesseract5.5.2 và repository-pinned models; development hoa_don_007 inputSHA trong receipt.
Không gold/annotation/holdout/fixture inference fallback/tuning/accuracy. AOSP API36ARM64/macOS/
Oracle21.0.1; CI pinnedTemurin21.0.10 riêng, chỉ compile instrumented tests.

```sh
./android/gradlew -p android :app:clean :app:assembleDebug :app:lintDebug \
  :app:testDebugUnitTest :app:assembleRelease :app:lintRelease
./android/gradlew -p android :app:connectedDebugAndroidTest
```

[PR114](https://github.com/teamfuturetime/document-inteligence/pull/114) base feature110 để Tuấn
review độc lập; không sửa branch của Tuấn. #108 kế thừa và kiểm null/revision3/actualchooser
stress riêng. CI đúng final head/run URLs nằm trên PR, không lấy oldCI thay source mới.
Chưa self-approve/resolve/merge main/close issue; #100/111 cần review/Leader/main integration.
API24/real-device/TalkBack/productionHTTPS/signing/OCRquality không được claim.
