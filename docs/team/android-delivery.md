# Phân công Android song song

Theo yêu cầu owner04/12 và [ADR0012](../decisions/0012-parallel-android-client.md).
Cha#94/#40; [entry point Android](../../android/README.md). Từng owner tự xác nhận, không
suy đã nhận/bắt đầu từ assignee. Reviewer tự review bằng account mình.

| Issue | Owner chính | Reviewer | Đầu ra / dependency |
|---|---|---|---|
| #95 | tuanqtb123-creator | congtri2103 | App shell + wrapper/pins + build/lint/tests CI; sau nền repo |
| #96 | congtri2103 | tuanqtb123-creator | Emulator loopback + cookie/CSRF/session proof; khảo sát ngay, tích hợp sau95 |
| #97 | tuanqtb123-creator | congtri2103 | Photo Picker/preview/rotation/cancel; sau95, mock rõ contract |
| #98 | congtri2103 | tuanqtb123-creator | Raw upload/idempotency/status/readiness; sau95/96, ghép97 |
| #99 | tuanqtb123-creator | congtri2103 | Review/null/CAS/confirm/export; sau97/98 |
| #100 | congtri2103 | tuanqtb123-creator | Emulator native end-to-end/errors/owner; sau các lát cắt tích hợp |

## Điều chỉnh công suất

Tuấn/Trí ưu tiên một task Android đang code và review chéo, không vừa gánh toàn hàng đợi
backend/QA cũ. #82 extraction và #84 stability chuyển về canhtungdz, giữ candidate gates;
PR89 và authorship Trí vẫn giữ để bàn giao/tiếp tục có nguồn. #79/#80 review92/93 và reviewer
đề xuất81 chuyển về canhtungdz; Quang tiếp tục pipeline, Thảo tiếp tục web85.
Các issue đóng trước đó giữ nguyên. #88 security/#87 runbook vẫn là backlog riêng.

## Checkpoints

1. Sau PR nền được review/tích hợp, Tuấn nhận95; Trí xác nhận96, khảo sát API hiện hành.
2. Hai người ghi agreed interface cho URI/file, API results/state/error; mock theo contracts,
   không cần đợi OCR candidate mới để làm UI. Không giả có generated Kotlin client khi chưa có.
3. #96 là transport/auth proof: emulator10.0.2.2, backend loopback, debug-vs-release profiles,
   cookie+CSRF+login-origin. Nếu cần đổi backend, mở/lập task có diff/tests riêng trong scope,
   giữ web compatibility và domain/schema source chuẩn; token auth không tự phát sinh.
4. Chọn ảnh synthetic→raw upload202→bounded status poll→kết quả trước. Sau đó mới
   review/null/409/confirm/export. Camera, background uploads và real device là follow-up
   có acceptance riêng, không tự mở public backend để demo.
5. Mỗi PR có source SHA/checks/giới hạn, reviewer đúng người và CI thật trước merge.
   Android acceptance chỉ được nhận sau emulator/native backend; quality OCR vẫn tách biệt.
