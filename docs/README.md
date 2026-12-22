# Tài liệu hiện hành

[Demo và tái lập OCR](demo/README.md) · [Android](../android/README.md) · [Xuất báo cáo](product/export-runbook.md) · [Xử lý lỗi](operations/troubleshooting.md)

Bắt đầu tại [README root](../README.md). Nền sản phẩm docintel/SQLite/pipeline đã có trên `main`; tạo nhánh task từ main mới nhất. Foundation reports, snapshot consolidation và các nhánh cá nhân là lịch sử có nguồn gốc.

| Cần làm gì | Nguồn chuẩn |
|---|---|
| Cài, cấu hình, chạy, check | [README root](../README.md), scripts/dev.py |
| Phát triển/PR/review | [CONTRIBUTING](../CONTRIBUTING.md), [GitHub approval package](governance/github-setup.md) |
| Nhận việc và phối hợp môn học trên GitHub | [Hướng dẫn thành viên](team/github-collaboration.md), [quy ước agent](../AGENTS.md) |
| Trao đổi và chốt quyết định trên Discussions | [Hướng dẫn thành viên/agent và prompt dùng ngay](team/github-discussions.md) |
| Source Android #185 | [Integration/runbook](../android/docs/source-evidence.md), [local validation và giới hạn](reports/android-source-185-2026-12-18.md) |
| Thư viện Android #182 | [Flow/runbook](../android/docs/document-library.md), [validation và giới hạn](reports/android-library-182-2026-12-18.md) |
| Core E2E Android #100 — chờ aggregate review/Leader | [Refresh 22/12](reports/android-core-refresh-100-2026-12-22.md), [receipt](evidence/android-core-refresh-100-2026-12-22.json) |
| Android song song | [Client](../android/README.md), [phân công/review chéo](team/android-delivery.md), [ADR0012](decisions/0012-parallel-android-client.md) |
| Paddle-profile Android #291 — preparation, execution blocked | [Source gate, per-API case matrix và preflight](testing/android-paddle-client-291.md) |
| Session Android #96 | [Contract/core preparation](../android/docs/session-api.md), [kiểm chứng và pending](reports/android-session-preparation-2026-12-04.md) |
| Kiến trúc sản phẩm | [product/architecture](product/architecture.md), [contracts](../contracts/README.md) |
| Web local #85 — preparation; final acceptance BLOCKED | [Current matrix](testing/web-local-acceptance-85.md), [candidate/dependency audit và R120-01](reports/web-local-audit-85-2026-12-21.md), [native provenance](evidence/web-local-preparation-85-2026-12-21.json) |
| Xuất từng tài liệu trên web — JSON/XLSX/DOCX/PNG/PPTX đã tích hợp; final acceptance PENDING | [Runbook/thao tác/limits](product/export-runbook.md), [post-merge140 và bảng10issues](reports/export-post-merge-140.md), [walkthrough141](reports/export-runbook-141.md) |
| Đặc tả và evidence export | [Layout/field mapping](product/export-formats.md), [API/snapshot/event](product/export-api.md), [matrix140](testing/export-acceptance-140.md), [report c753](reports/export-acceptance-140-sync-c7539ed0.md), [ADR0013](decisions/0013-confirmed-document-export-formats.md) |
| OCR/evidence/metrics | [source lineage](ml/source-lineage.md), [protocol](ml/evaluation-protocol.md), [dataset](../data/product/README.md) |
| Baseline local #78, đo ngày 02/12/2026 | [Native development/validation, provenance và bàn giao #79](reports/ocr-baseline-2026-12-02/README.md) — phép đo, không candidate/quality approval |
| Pilot nhận dạng #81, đo ngày 12/12/2026 | [PSM 4 và PSM 6 trên development](reports/ocr-recognition-2026-12-12/README.md) — bằng chứng development |
| Validation nhận dạng #81, đo ngày 18/12/2026 | [PSM 4 và PSM 6 trên validation](reports/ocr-recognition-2026-12-18/README.md) — chờ quyết định candidate |
| Triage dependency frontend | [Tooling advisory và audit snapshot](operations/frontend-tooling-security.md), [parse5 remediation #308](reports/parse5-308.md), [semver remediation #325](reports/semver-325.md) |
| Demo/backup | [runbook](product/runbook.md) |
| Session, tài khoản, ownership và migration | [Auth operations](operations/auth-ownership.md), [ADR0011](decisions/0011-authentication-ownership.md) |
| Thông báo xác nhận local | [Notification operations](operations/confirmation-notifications.md), [ADR0009](decisions/0009-confirmation-notifications.md) |
| Quyết định nền và port | [ADR0008](decisions/0008-primary-invoice-platform.md), [audit](repository-audit.md), [inventory](branch-inventory.md), [migration](consolidation-plan.md) |
| Kết quả thực tế | [consolidation verification](consolidation-verification.md), [GitHub publication](github-publication.md) |
| Bản đồ code | [STACK](codebase/STACK.md), [STRUCTURE](codebase/STRUCTURE.md), [ARCHITECTURE](codebase/ARCHITECTURE.md), [CONVENTIONS](codebase/CONVENTIONS.md), [INTEGRATIONS](codebase/INTEGRATIONS.md), [TESTING](codebase/TESTING.md), [CONCERNS](codebase/CONCERNS.md) |
| Bài tập cá nhân | [Chỉ mục bảo toàn](../homework/README.md) |

## Lịch sử, không dùng như hướng dẫn chạy chính

`reports/`, `planning/team-delivery-plan-2026-10-20.*`, ADR0001..0007 và các tài liệu FOUNDATION/contract_fixture giữ context tại thời điểm tạo. [Product verification 24/10](reports/product-verification-2026-10-24.md) là evidence cũ có model/runtime riêng; [foundation verification](reports/foundation-verification.md) không còn mô tả toàn bộ sản phẩm. Requirements/traceability giữ IDs; scope/product-traceability được đọc cùng ADR0008, không suy những BL cũ chưa có tính năng từ văn bản lịch sử.
