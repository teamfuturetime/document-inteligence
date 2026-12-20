# EX-11 / #139 — PowerPoint web download và package readback

Parent #128, dependency #131 CLOSED; backend #138/PR #252 còn OPEN khi bắt đầu.
Owner cho phép stacked implementation. Worktree `.worktrees/issue-139`, branch
`feat/139-export-pptx-web` từ HEAD backend thực
`3b7e281010810a1a519525f31aa998c2d403307d`; latest main lúc fetch
`6afe18801b4b327632efd4c54a38fcb4cda908f2` đã chứa PNG web. Không sửa worktree/evidence
#138 hoặc các task trước. PR target `feat/138-export-pptx` khi dependency chưa merge.
CI stacked chỉ tạm thời; sau tích hợp cần target main và CI đúng final HEAD/base.

## Hành vi và kiểm tra

Chỉ thêm PowerPoint vào inventory và guidance từng tài liệu của shared controls.
Giữ JSON default, authenticated Blob bytes, guards/session/dirty/row locks, duplicate
lock, cancellation, manual retry, error diagnostics, object URL cleanup và focus.
Không backend/contracts/generated changes hoặc frontend renderer mới.

Frontend contracts/typecheck/lint/format/tests/build đã PASS trước thêm hai busy
tests cuối:334 tests. Busy save/confirm matrix bổ sung và focused ReviewPanel73PASS.
Ruff193/contracts29/data6+150/repository214/evaluator6/frozen30 checks PASS trước
thêm docs này; final validation và source/evidence inventory cập nhật trên PR.

Focused browser lượt đầu:6PASS/1FAIL. Application test thêm sentinel vào16000 ký tự
làm vượt domain max; backend từ chối đúng. Chỉ sửa test input về15980 W + sentinel
` KẾT_THÚC_139`, không đổi expected/validation/backend để che bug. Application chạy
lại1PASS, gồm download thật58slides và exact readback/sentinel. Synthetic Google
transport suite2PASS, đủ21headers/ba items, null/zero/leading-zero decimal/Unicode.

Runtime packets/PPTX/JSON/screenshots/logs giữ ngoài Git tại
`runtime/verification/pptx-web-139/`. Các lần pre-commit ghi source SHA backend
3b7e281 với task diff chưa commit; không gọi chúng là clean-source final capture.

## Giới hạn evidence

Browser UI/backend/SQLite và python-pptx thật. Invoice/application suites chạy native
Tesseract trên permitted synthetic images rồi scripted review; không benchmark OCR.
Invoice v2 dùng synthetic Google transport rõ ràng, không Google live. JSON export
và PPTX là hai request: persisted business data/identity/provenance exact; timestamp
PPTX phải trong khoảng hai thời điểm, không được gọi là timestamp của JSON request.
Receipt nghĩa tạo file server thành công, không bảo đảm người dùng đã lưu.

Package readback kiểm toàn bộ ordered cells/fragments, chỉ bỏ explicit a:br layout;
không trim/normalize. Không chứng minh visual layout. Agent đã xem hai browser
controls screenshots desktop1280/light và mobile390/dark: wrapping rõ, không tràn
ngang, focus ring nhìn thấy. Đây là UI evidence dùng HTTP doubles, không slide render.

Không fresh render/visual slides của các file tải qua UI trong #139. Visual evidence
chỉ kế thừa [#138 clean214570b,33slides LibreOffice24.2.7.2/Noto Sans2.008](pptx-export-138-2026-12-20.md);
renderer không đổi trong #139, nhưng các file/source của packet138 khác packet139.
Không nhận33slides đó là execution mới. PPTX không embedded font; Microsoft PowerPoint,
Google live và independent human visual QA NOT RUN trong lượt139.

Chưa đề xuất merge: cần backend138 tích hợp, retarget main và required CI mới;
Trí/congtri2103 và Tùng/canhtungdz tự review. Không request Quang, tự approve/merge,
đóng139 hoặc bắt đầu140/141.
