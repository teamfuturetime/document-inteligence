# Thay đổi

Các mốc dưới đây theo phiên bản backend tại PR tích hợp. [Quy tắc phát hành](docs/release-policy.md).

## v0.12.0 — PaddleOCR

[PR #266](https://github.com/teamfuturetime/document-inteligence/pull/266) · [Product CI](https://github.com/teamfuturetime/document-inteligence/actions/runs/50780619110)

- **Added** — Engine local tùy chọn cho hóa đơn.
- **Changed** — Capabilities mô tả profile khả dụng. Tesseract vẫn là mặc định. [So sánh phát triển](docs/reports/paddle-tesseract-development-244.md) được bổ sung qua [#275](https://github.com/teamfuturetime/document-inteligence/pull/275).
- **Fixed** — Chặn thêm thao tác mạng trong runtime Paddle (6cb2a416).
- **Known limitations** — Thử nghiệm CPU trên ba mẫu có hash, còn thiếu bảy mẫu HD.

## v0.11.0 — PowerPoint

[PR #252](https://github.com/teamfuturetime/document-inteligence/pull/252) · [Product CI](https://github.com/teamfuturetime/document-inteligence/actions/runs/50619781598)

- **Added** — Báo cáo PPTX 16:9 cho v1 và v2.
- **Changed** — Metadata và bảng hàng phân trang theo slide. [#262](https://github.com/teamfuturetime/document-inteligence/pull/262) bổ sung kiểm tra tích hợp.
- **Fixed** — Giữ nhóm hàng ngắn trong một slide (214570b4).
- **Known limitations** — [Bàn giao và nghiệm thu cuối](docs/reports/export-post-merge-140.md) còn mở.

## v0.10.0 — PNG

[PR #249](https://github.com/teamfuturetime/document-inteligence/pull/249) · [Product CI](https://github.com/teamfuturetime/document-inteligence/actions/runs/50588265143)

- **Added** — Phiếu RGB rộng 1600 px.
- **Changed** — Kiểm giới hạn 16 triệu pixel trước khi xuất.
- **Fixed** — Giải phóng raster khi render thất bại (6c88c15c).
- **Known limitations** — Báo cáo quá lớn bị từ chối.

## v0.9.0 — Word

[PR #234](https://github.com/teamfuturetime/document-inteligence/pull/234) · [Product CI](https://github.com/teamfuturetime/document-inteligence/actions/runs/50521004308)

- **Added** — DOCX A4 từ bản đã xác nhận.
- **Changed** — Bảng nhãn và giá trị có thể trải qua nhiều trang.
- **Fixed** — Giữ nhãn giá trị trống v2 cùng nhau khi ngắt trang (5990f3a5).
- **Known limitations** — Phân trang hiển thị phụ thuộc trình đọc và font.

## v0.8.0 — Excel

[PR #193](https://github.com/teamfuturetime/document-inteligence/pull/193) · [Product CI](https://github.com/teamfuturetime/document-inteligence/actions/runs/50498033535)

- **Added** — XLSX với hai sheet dữ liệu và thông tin.
- **Changed** — Kiểm tra quyền, run và revision khi tải.
- **Fixed** — Giữ null v2 và giá trị tiền chính xác (88e12f73).
- **Known limitations** — Từng tài liệu, không tổng hợp nhiều hóa đơn.

## v0.7.0 — Gemini và hóa đơn v2

[PR #216](https://github.com/teamfuturetime/document-inteligence/pull/216) · [Product CI](https://github.com/teamfuturetime/document-inteligence/actions/runs/50477792250)

- **Added** — Gemini/Gemma tùy chọn, bảng hàng động và sửa từng ô.
- **Changed** — Gửi theo từng lần đồng ý. Giữ những dòng trùng mã.
- **Fixed** — Tách số 0 khỏi tổng tiền vắng mặt (5512b1dd).
- **Known limitations** — [Ba mẫu synthetic](docs/evidence/gemini-invoices.md) cùng bố cục.

## PDF một trang 0.6.0 — 20/11/2026

Tích hợp trên nền main 0.5.0, giữ session/owner, autosave CAS, readiness, storage/backup và Windows gates; SQLite schema2/export1.0.0 không đổi.

Issue #6: đọc PDF một trang bằng PDFium trong subprocess, giới hạn bytes, trang, kích thước và deadline. Giữ raw source, preview PNG và OCR evidence cùng frame. Capabilities, OpenAPI và frontend types đồng bộ. Thêm kiểm thử lỗi PDF, native workflow và browser. Xem [vận hành PDF](docs/operations/single-page-pdf.md).

## Post-commit confirmation notifications — 12/11/2026

Issue #10: local logging notification sau transaction confirm, receipt tối thiểu và timeout cooperative. Giữ response/schema/export và transaction chính khi sender lỗi, không gửi lại cho confirmed retries. Cấu hình disabled/log, runbook và tests SQLite/cancellation/restart. Đã tích hợp qua [PR #18](https://github.com/teamfuturetime/document-inteligence/pull/18) theo [ADR0009](docs/decisions/0009-confirmation-notifications.md). Phạm vi là log local, không có email, webhook hoặc durable outbox.

## Upload ingress 0.2.1 — 12/11/2026

Issue #8: giới hạn tổng thời gian nhận body, số upload đồng thời và Uvicorn connection/task; kiểm Content-Length và byte stream trước persistence. Thêm lỗi receive/admission an toàn, giải phóng slot khi timeout/disconnect/cancel và giữ slot nếu thread lưu vẫn chạy; bảo toàn idempotent retry/queue semantics. Sinh lại OpenAPI/frontend types, bổ sung ASGI tests và probe HTTP loopback đo latency/RSS/tasks. Xem [budget và giới hạn](docs/operations/upload-ingress.md). Đây là thay đổi trên nhánh nhiệm vụ, chưa là release/tag đã xuất bản.

## Product local 0.2.0 — 24/10/2026

Theo yêu cầu mới, mở rộng nhatquang thành workflow local: package pipeline với Tesseract thật, pinned models/provenance, hai schemas; upload/storage/SQLite migrations/worker, immutable predictions, review revisions/conflicts, backend confirm/export; UI source evidence/history/dirty-state; 150 synthetic parents và model evaluator. Giữ fixture riêng và source lineage từ nền Quang/model lock Tùng. Sửa hash fixture theo Git LF bytes, không đổi gold/ảnh. Checks và giới hạn ở báo cáo product; chưa là release/tag/PR được xuất bản trên GitHub.

## Foundation 0.1.0 — 05/10/2026

Khởi tạo FastAPI + React/TypeScript trong repository hiện có; thêm domain models, contracts được sinh và kiểm tra drift, chuẩn hóa/validation, fixture adapters bật rõ, 6 ảnh synthetic và manifest, evaluator field-level cùng tests. Thêm UI đối chiếu chỉ xem, CI local configuration, Dockerfiles/Compose, tài liệu yêu cầu/ADR/dữ liệu/cộng tác/backlog và báo cáo verification. Chưa tích hợp OCR/model, persistence hoặc luồng review/export hoàn chỉnh. Đây là phiên bản nền cục bộ, chưa phải release đã xuất bản trên GitHub.
# 0.4.0 — session/ownership proposal (#11)

- Opt-in opaque cookie sessions, bounded login, CSRF and owner-scoped document/source/review/history/export/idempotency.
- SQLite schema 2, offline backed-up migration/adoption and CLI account administration; default local mode and export schema 1.0.0 preserved.
- Login/logout UI, cross-tab session changes and stale response/download isolation; native and browser checks for both modes.
- Pending independent PR review/scope approval and integration into main; not a public deployment or a security audit.
