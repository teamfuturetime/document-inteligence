# R106-01 — logout trước cancellable dispatch

congtri2103 có Codex hỗ trợ; sửa finding P2 của Tuấn tại
[review PR106](https://github.com/teamfuturetime/document-inteligence/pull/106#pullrequestreview-6195979017).
Source cuối đã kiểm `6c73a05e0d71d610c0be8dfa90acbb65846f45b1`.
[Receipt/source hashes](../evidence/android-logout-cancellation-2026-12-05.json).

## Tái hiện và sửa

Thêm native regression và tham số IO dispatcher trên base `5b2856f`, giữ nguyên hành vi
logout trước sửa. Android login alpha thật qua TCP tới backend auth/SQLite disposable;
giữ worker IO, gọi logout rồi background, nhả worker và refresh như resume.
Test FAIL đúng assertion: owner cũ trở lại dù số request logout là0. Đây là lỗi thật của
implementation trước sửa, không phải lỗi setup/import/timeout hoặc owner isolation server.

`SessionClient.prepareLogout()` chụp request Cookie/CSRF/Origin của phiên cũ và xóa
cookie/owner/generation đồng bộ. `SessionViewModel.logout()` hủy operation trước và prepare
ngay khi nhận intent, trước cả launch trên main và dispatch IO. Chỉ delivery chạy IO;
cancellation vẫn disconnect transport, không dùng NonCancellable cho network.

Snapshot chỉ gửi một lần, gắn generation và không install response cookie. Close chỉ bỏ
request được chụp, không forget client. Khi canceled-before-start, completion handler vẫn
close snapshot. Late204/401/cleanup hoặc request cũ chưa gửi không được xóa login mới.
Backend production/auth/contracts/defaults không đổi.

## Kiểm chứng

- Cùng native regression từ FAIL sang PASS: logout HTTP calls0, refresh không gửi cookie
  cũ, verified anonymous và không tự replay logout.
- Clean build output: debug/release APK và lint PASS; 24JVM/23native PASS,0failures/errors/skips.
- Sau adapter test cuối, source Git-clean `6c73a05`: build/lint debug/release và full24JVM/23native
  PASS. Production/native sources không đổi so với lượt clean-build trước đó.
- Bảy nhóm portable Java8 chạy với `-ea -Xlint:all,-options -Werror`; Gradle bridge chạy
  đủ sáu logout invariants. Giữ checker không phụ thuộc JUnit; không bỏ hoặc suppress checks.
- JVM scheduler giữ main launch để kiểm xóa local ngay, canceled-before-body drop snapshot
  và resume chỉ đọc. Core latches kiểm late204/401 sau beta login, stale queued request,
  close/cancel và không replay. Native gateway kiểm delivery ngoài main và captured headers.

Môi trường macOS ARM64/Oracle JDK21.0.1/AOSP API36 ARM64, cùng SDK/pins của report96 trước;
CI vẫn pin Temurin21.0.10. Commands/log hashes và source hashes nằm trong receipt.
Lượt thử portable checker ban đầu phát hiện JUnit dependency; đã chuyển sang executable
core + bridge. Khi mở rộng lease test của nhánh98, strict javac cũng bắt resource-close
warnings; sửa test dùng finally thay vì hạ cảnh báo. Các lần sửa này không thay backend.

## Bàn giao

#107/#108 phải nhận correction và được kiểm trên actual source riêng. Native/JVM PASS
không tự thay review của Tuấn hoặc CI của commit mới; reviewer cần re-review R106-01.
Không tự resolve thread, approve, merge hoặc đóng issue.

Nếu hủy trước khi gửi, bảo đảm là session local đã xóa; không khẳng định server đã thu hồi
cookie cũ. Không lưu snapshot hoặc tự retry logout sau resume. #100 vẫn phụ thuộc UI #99;
không nhận native API tests là UI acceptance, real-device/HTTPS hoặc OCR quality proof.
