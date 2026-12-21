# Product traceability trên nhatquang — 24/10/2026

## Cập nhật export trên main3ddf4cd6 — 21/12/2026

MVP-06 đã có JSON/XLSX/DOCX/PNG/PPTX từng tài liệu, giữ MVP-04/MVP-05/DATA-01.
Invoice v2 có đủ headers/items theo mappings riêng. [Runbook #141](../product/export-runbook.md),
[matrix #140](../testing/export-acceptance-140.md) và [bảng trạng thái10issues](../reports/export-post-merge-140.md)
liên kết implementation/actual merges/integrated CI với evidence. Technical execution
#140 không thay final acceptance: packet delivery/human sign-off/dependency decisions
PENDING. Bảng EX-01 bên dưới là snapshot thiết kế, không capability inventory hiện tại;
gates #84/#85 giữ nguyên.

## Mở rộng PRODUCT_MVP export — thiết kế EX-01, 09/12/2026

Theo [scope](scope.md) và [ADR0013](../decisions/0013-confirmed-document-export-formats.md),
[#129](https://github.com/teamfuturetime/document-inteligence/issues/129) chỉ bổ sung
đặc tả. Các hàng sau không thay trạng thái evidence lịch sử, không tuyên bố bốn
định dạng đã implemented/verified hoặc mở gate nghiệm thu cuối #85.
EX-01..EX-13 là mã công việc trong #128, I/A/B/H/S là case IDs, không requirement IDs mới.

| Requirement giữ nguyên | Mở rộng theo owner | Thiết kế / ca input → output | Kiểm / bàn giao dự kiến | Trạng thái |
| --- | --- | --- | --- | --- |
| MVP-06 | Một file XLSX/DOCX/PNG/PPTX cho mỗi hoa_don/don_de_nghi confirmed; giữ JSON | [5/7 field mappings, layout và metadata](../product/export-formats.md); [I-01..08, A-01..08, B-01..05](../testing/export-acceptance.md) | Domain-input/mapping và docs links ở #129; render/roundtrip/visual ở #132/#134/#136/#138, native/browser #140 | Specified; renderer acceptance pending |
| MVP-06 | API additive và MIME/attachment/no-store; latest snapshot và exported event có format | [H-01..06, S-01..07](../product/export-api.md) | Snapshot/JSON regression #130; HTTP/contracts tại các issue backend; web helper #131 | Specified; runtime contract giữ nguyên tới implementation |
| MVP-04 | Review persisted; dirty form không được xuất, explicit null không fallback prediction | [A-07/A-08](../testing/export-acceptance.md), [S-02/S-03](../product/export-api.md) | Guard/concurrency tests trên SQLite thật #130 và #140 | Existing behavior preserved by design; new-format tests pending |
| MVP-05 | Final validation, Unicode/ID/date/integer0/giới hạn tiền, chặn dữ liệu sai | [I-01..08/A-01..06](../testing/export-acceptance.md), [mapping](../product/export-formats.md) | Domain/example checks #129, negative/API/typed-cell regression khi triển khai | Specified; không đổi validators |
| DATA-01 | Synthetic/sample và provenance đúng; Noto Sans có nguồn/license/hash khi bundle | [mẫu synthetic và B-05](../testing/export-acceptance.md), [font spec](../product/export-formats.md) | Chỉ input thiết kế ở #129; font manifest/visual evidence #136/#140; runbook #141 | Specified; không thêm dữ liệu thật/font binary ở EX-01 |

Nguồn hiện hành khi viết spec: main `f10b35a`, DEFINITIONS/FinalInvoiceData/
FinalApplicationData/ProductExportArtifact, service và route JSON. PR EX-01 báo lệnh
thực chạy/HEAD/CI; các case renderer chưa chạy không gán PASS hoặc dùng làm benchmark.

## Snapshot evidence lịch sử của candidate 0.2.0

Trạng thái dưới đây dành cho candidate local 0.2.0, không thay bảng foundation lịch sử hoặc xác nhận giảng viên/nhóm đã nghiệm thu. Verified chỉ áp dụng checks/evidence đã chỉ ra; remote CI/Docker và review nhãn bởi nhóm còn pending.

| requirement_id | description | source | module | implementation_status | test_or_check | evidence_path | backlog_id |
| --- | --- | --- | --- | --- | --- | --- | --- |
| MVP-01 | OCR thật vie+eng | COURSE_REQUIRED | pipeline/tesseract, image worker | verified local | Native OCR/timeout/model-hash/geometry tests | evaluation/reports/product-native-2026-10-24.json | BL-002/003 |
| MVP-02 | Trích xuất theo schema, evidence | COURSE_REQUIRED | pipeline/extraction, domain/documents, adapter | verified local | 5 invoice/7 application fields, ambiguity/null/evidence checks | evaluation/runs/2026-10-24-test-frozen/report.json | BL-001/004 |
| MVP-03 | Confidence và abstention | COURSE_REQUIRED | PipelineConfig, confidence policy 1.1.0 | verified on validation | Policy grid trên validation, low-score null giữ evidence; không calibrated | evaluation/reports/confidence-selection-2026-10-24.json | BL-010 |
| MVP-04 | Review/sửa/lưu/reload | COURSE_REQUIRED | DocumentService, ReviewPanel | verified local | Explicit-null, hai clients CAS, dirty/conflict UI, restart/reprocess | backend/tests/test_product.py; frontend/src/features/documents/ReviewPanel.test.tsx | BL-005/006 |
| MVP-05 | Validation draft/final | COURSE_REQUIRED | domain/documents | verified local | Invalid draft lưu được; confirm invalid/missing chặn; calendar/types/zero | backend/tests/test_product.py; pipeline/tests/test_pipeline.py | BL-001/006 |
| MVP-06 | Server export đúng revision | COURSE_REQUIRED | services/documents.export, API route | verified local | Stale/unconfirmed/approved injection bị từ chối, browser download thực | contracts/examples/product-export-synthetic.json | BL-007 |
| DATA-01 | Synthetic/sample only | COURSE_REQUIRED | API/input provenance, generators | verified for bundled data | Synthetic marker/nguồn/font hashes, không file font/models/DB trong Git | data/manifests/product.json | BL-008 |
| EVD-01 | Golden dataset | COURSE_REQUIRED | data/product, manifests | implemented; group review pending | 150 parents, hashes/splits/types/bounds; chưa giả review chéo đủ nhãn | data/product/README.md | BL-008 |
| EVD-02 | Field metrics | COURSE_REQUIRED | evaluation/product | verified on reported runs | TP/FP/FN, present/readable, absent/unreadable, support/exclusions, zero denominator | backend/tests/test_product_evaluation.py; evaluation/runs/2026-10-24-test-frozen | BL-009 |
| EVD-03 | Error taxonomy | COURSE_REQUIRED | evaluation error records, docs/ml | verified on development errors | Agent đối chiếu ảnh/OCR cho 5 lỗi trên 4 documents; lỗi còn mở, group review pending | evaluation/reports/error-triage-2026-10-24.json | BL-009 |
| EVD-04 | Model/config/run versions | COURSE_REQUIRED | pipeline/provenance, release manifest | verified local | Pinned weights, config/rules/source hashes, actual Git dirty/runtime | evaluation/reports/product-candidate-2026-10-24.json | BL-009 |
| ENG-01 | Cài/chạy lại | FOUNDATION_REQUIRED | uv/npm, runbook, backup | verified native; Docker pending | Native Windows/browser, lockfiles, backup/restore; chưa container execution | docs/reports/product-verification-2026-10-24.md | BL-012 |
| ENG-02 | Cộng tác issue/PR | FOUNDATION_REQUIRED | handoff, existing templates | implemented local | Branch nhatquang, source lineage; không bịa remote PR/review | docs/product/integration-handoff.md | BL-001/012 |
| ENG-03 | Checks/CI | FOUNDATION_REQUIRED | Python/frontend tests, CI YAML | verified local; remote pending | 72 Python tests, 7 UI tests, native 14 checks, contracts/build/lint | docs/reports/product-verification-2026-10-24.md | BL-012 |
| ENG-04 | Capability trung thực | FOUNDATION_REQUIRED | capabilities/UI/provenance | verified local | Provider unavailable không fallback, fixture tách model, score không probability | backend/tests/test_api.py; docs/reports/product-verification-2026-10-24.md | BL-012 |
