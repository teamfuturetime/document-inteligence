# Session verification overlap harness — #113 follow-up

canhtungdz với Codex hỗ trợ. Base main `f54e180393e65b187a5eec45d0dd62159b810b8d`,
gồm PR117/118/119; production không đổi trong follow-up này.

## Failure và nguyên nhân fixture

[Product CI48046024029](https://github.com/teamfuturetime/document-inteligence/actions/runs/48046024029)
trên main `c4cd8b5` fail tại auth.spec.ts:655: expected logout writes0, actual1.
Các job backend/frontend/Windows/OCR/evaluation pass; Browser E2E và Product checks fail.
Giữ log/failure gốc; không rerun để nhận là đã sửa hoặc gộp CI xanh của branch khác.

Fixture cũ chỉ hold một auth/session response với times:1. Readiness và focus watcher
có thể tạo các lookups song song; lookup mới hơn có thể xác minh hợp lệ rồi mở nút
giữa assertion disabled và evaluate(click). Khi đó expected writes0 không còn gắn với
verification đang bị giữ. Đây là gap điều khiển fixture, không là bằng chứng rằng
production phải tiếp tục chặn logout sau khi identity đã được xác minh hợp lệ.
Chưa có trace đủ để khẳng định mọi interleaving của historical CI đã được tái tạo.

## Thay đổi và kiểm chứng

- Đợi readiness ban đầu trước khi đặt gate; hold mọi session lookup trong giai đoạn
  kiểm thay vì chỉ lookup đầu tiên.
- Chủ động trigger focus và nút retry readiness; đợi ít nhất hai responses đã vào gate.
  Sau đó mới kiểm disabled/click/0writes, release gate, không replay và một fresh click.
- Giữ nguyên asserts Login/204/0writes/1write, timeout/retries và cancellation/owner semantics.
  Không sleep, suppress assertion hoặc đổi expected product behavior.
- Focused native auth case PASS1/1; frontend-check PASS contracts/typecheck/lint/format,
  106unit tests/build. Full native auth suite PASS9/9, gồm explicit concurrent lookup,
  tab nền, owner switch và late responses; transport holds được ghi rõ.

Môi trường: macOS arm64, Node24.16.0/npm11.13.0, Python3.14.5,
Chromium156.0.8078.4, Tesseract5.5.2 và pinned vie/eng hiện có. Backend helper dùng
runtime tạm/synthetic identities; transport holds được điều khiển có chủ đích. Không
gọi đây là benchmark OCR hoặc môi trường filesystem cô lập toàn máy.

Issue113 giữ mở tới independent review/integration/checks; owner đã cho phép merge
đợt frontend nhưng không tự approve PR do mình tạo hoặc bypass branch protection.
