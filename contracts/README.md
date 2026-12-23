# Nguồn chuẩn hợp đồng

## App 0.13.0 — Chọn model Google AI Studio theo từng lần xử lý

`Capabilities` bổ sung `gemini_models` (danh sách model trong allowlist khi Google khả dụng, mặc định rỗng) và `gemini_fallback_model` (model dự phòng nếu được cấu hình, ngược lại `null`). Request `POST /api/v1/documents` thêm query tùy chọn `model` (1–100 ký tự) và `ReprocessRequest` thêm trường tùy chọn `model` (1–100 ký tự). OpenAPI, generated schemas, frontend types và readiness examples được cập nhật đồng bộ qua generators; JSON schema 1.0.0/2.0.0 và DB schema 2 không đổi.

## App 0.11.0 — PPTX v1/v2

Binary export inventory thêm `pptx`, MIME PowerPoint và editable16:9 report cho
invoice v1/application/v2 đủ headers/items. Shared persisted snapshot/guards và
receipt ordering giữ nguyên. OpenAPI/generated types và readiness examples được
cập nhật qua generators; JSON schemas1.0.0/2.0.0, DB schema2 không đổi.
Xem [API](../docs/product/export-api.md#pptx--app-0110),
[mapping/pagination/fonts](../docs/product/pptx-invoice-v2.md).
Không bật frontend selector trước #139.

## App 0.10.0 — PNG v1/v2

Binary route thêm `png` bên cạnh `xlsx`, `docx`; run/revision bắt buộc và shared
session/owner/latest/confirmed/valid guards giữ nguyên. OpenAPI khai báo `image/png`,
canonical attachment và ví dụ422 `EXPORT_TOO_LARGE` riêng cho PNG; generated types
và readiness examples đồng bộ. JSON artifact 1.0.0/2.0.0, DB schema 2 không đổi.
Không thêm frontend selector PNG trước #137. Xem [API](../docs/product/export-api.md#png--app-0100),
[mapping/budget/font](../docs/product/png-invoice-v2.md) và
[native HTTP/visual evidence](../docs/reports/png-export-136-2026-12-20.md).

## App 0.9.0 — DOCX v1/v2

Binary route thêm `docx` bên cạnh `xlsx` với run/revision bắt buộc. OpenAPI khai
báo MIME Word, binary response, attachment và error envelope chung; frontend
types/readiness examples được generate đồng bộ. Không thay JSON artifact
schema 1.0.0/2.0.0 hoặc DB schema 2. Không thêm frontend selector trước #135.
Xem [API](../docs/product/export-api.md#docx--app-090),
[mapping](../docs/product/docx-invoice-v2.md) và
[native evidence](../docs/reports/docx-export-134-2026-12-20.md).

## App 0.7.0 — nhánh thử nghiệm Google

Upload truyền query `provider=gemini&send_to_google=true`. Reprocess truyền
cùng hai trường trong JSON với expected_run_id. Mặc định Local. Capabilities
có gemini_model khi đã cấu hình, gemini_error khi không dùng được, ocr_ready
giữ nghĩa Local. Chỉ hóa đơn dùng Google. Xem [ADR](../docs/decisions/0014-gemini-invoices.md).

ProductRun.invoice giữ bản máy. ReviewRequest.invoice_edits thay toàn bộ bảng
theo revision, bỏ qua thuộc tính để giữ bản trước. Ô không sửa dùng giá trị máy,
ô đã sửa với reviewed_value null là xóa. Mỗi dòng có row_id hex 32 ký tự riêng.
ProductRevision.invoice_errors chặn xác nhận, invoice_warnings chỉ cảnh báo.
Export Google dùng [2.0.0](examples/invoice-v2.json), Local và đơn đề nghị giữ
1.0.0. SQLite schema 2 dùng result_json và fields_json. Không chạy bản cũ
trên runtime đã có bảng hàng, hãy sao lưu trước thử nghiệm.

## App 0.8.0 — XLSX v1/v2

App **0.8.0** thêm `GET /api/v1/documents/{document_id}/export/xlsx` qua route binary,
với `run_id` và `revision` bắt buộc. OpenAPI chỉ hỗ trợ `xlsx` trên route mới
và khai báo MIME XLSX, response binary, attachment và ErrorEnvelope.
JSON export giữ schema 1.0.0 cho Local/đơn đề nghị, schema 2.0.0 cho invoice chi tiết từ #216; DB schema 2 giữ nguyên.
Xem [ví dụ tải XLSX](../docs/product/export-api.md#lỗi-và-hành-vi-client).

App **0.8.0** công bố `422 EXPORT_TOO_LARGE` cho XLSX khi chuỗi sau encoding vượt
giới hạn ô. OpenAPI có ví dụ `ErrorEnvelope` cho trường hợp này. Cùng run/revision có
thể tải JSON để lấy dữ liệu đầy đủ. XLSX invoice v2 có đủ header và `Hang hoa`
theo [mapping](../docs/product/xlsx-invoice-v2.md); nullable paths, exact decimal
text và exact monetary metadata không đổi dữ liệu JSON. Không thêm format vào UI
trước #133. [Excel roundtrip evidence](../docs/reports/xlsx-invoice-v2-2026-12-19.md).

Thiết kế mở rộng export XLSX/DOCX/PNG/PPTX ở [EX-01 API/snapshot spec](../docs/product/export-api.md)
và [ADR0013](../docs/decisions/0013-confirmed-document-export-formats.md) mô tả các
định dạng triển khai theo từng lát cắt. Các định dạng binary tiếp theo phải cập nhật
app version và sinh đồng bộ contracts/types/examples/tests khi bổ sung API.
EX-01 / Issue #129 chỉ đặc tả, không sửa generated hoặc tăng product/export schema1.0.0/DB schema2.

App **0.5.0** bổ sung `GET /api/v1/readiness` từ backend domain `Readiness`:
HTTP200/status ready hoặc HTTP503/status not_ready dùng cùng response schema. Health liveness
giữ tương thích; readiness chỉ trả lifecycle/DB/worker/provider/profile, không data/counts/paths.
Provider là startup snapshot được ghi rõ, poll không chạy OCR/probe models/migrate.
Schema DB2/export1.0.0 giữ nguyên. Xem [readiness contract](../docs/operations/readiness.md).

App **0.4.0** thêm session opt-in theo [ADR0011](../docs/decisions/0011-authentication-ownership.md).
`docintel.domain.auth` là nguồn Credentials/UserIdentity/SessionState; schema và types được sinh cùng generator.
`GET /auth/session` trả mode và user/CSRF hiện hành; không trả cookie token hoặc password/hash.
Session mode yêu cầu cookie HttpOnly cho product endpoints và `X-CSRF-Token` cho POST/PUT;
login yêu cầu JSON, `X-Requested-With: docintel` và Origin chính xác.
Local mode giữ namespace reserved `local`. 401 là phiên thiếu/hết hạn, 403 là origin/CSRF sai,
404 dùng chung cho tài liệu không tồn tại/khác owner. Không retry write tự động khi đổi phiên.
Examples `session-local.json`/`session-anonymous.json` không chứa tài khoản mặc định hoặc secret.
SQLite schema 2 cần offline migration cho runtime schema 1 có dữ liệu; export schema 1.0.0 giữ nguyên.

App 0.3.1 hardens the optional status contract: omitted/null `expected_status`
means `draft`, including for legacy clients. A confirmed review can only be
reopened with explicit `expected_status=confirmed` and the current revision.
This intentionally rejects implicit reopening by old clients with HTTP 409;
their draft saves remain compatible. No database migration is required.

App 0.3.0 adds optional `ReviewRequest.expected_status` for atomic review-state
CAS alongside revision CAS. The autosave UI always supplies it; legacy clients
may omit it. See [autosave contract and compatibility](../docs/product/autosave.md).

App 0.2.0 bổ sung nguồn chuẩn `docintel.domain.documents`: invoice/application workflow, review requests, history và persisted export. Product schema 1.0.0 sinh cùng generator; không đổi nghĩa foundation fixture schema 1.0.0. `pipeline.models` chỉ là DTO implementation được adapter chuyển sang backend domain, không nguồn HTTP thứ hai.

App 0.2.1 bổ sung receive/admission budget cho upload và OpenAPI lỗi 400/408; envelope lỗi và product/export schema giữ nguyên. [Chi tiết lỗi, retry và budget](../docs/operations/upload-ingress.md).

App **0.6.0** thêm PDF một trang vào upload raw và `upload_media_types` trong capabilities, kế thừa readiness, session và autosave. SQLite schema 2 và product/export schema 1.0.0 giữ nguyên. Xem [ngân sách và lỗi PDF](../docs/operations/single-page-pdf.md).

Domain models backend và FastAPI là nguồn chuẩn. `generated/*.schema.json` (JSON Schema 2020-12) và `generated/openapi.json` được sinh bằng:

```powershell
uv run --project backend --locked python scripts/generate_contracts.py
npm --prefix frontend run contracts:generate
```

CI dùng `--check` và `npm --prefix frontend run contracts:check` so sánh nội dung, fail nếu drift. Script frontend sinh `src/lib/api.generated.ts` qua openapi-typescript; API client dùng types này. Không sửa bản sinh bằng tay. Business validators/test là nguồn quy tắc lịch và liên trường mà JSON Schema cấu trúc không diễn đạt hết.

Examples: `fixture-view.json` response thật của adapter fixture; `export-fixture.json` **minh họa trạng thái confirmed**, không có reviewer/persistence thật; `draft-invalid.json` hợp lệ với draft nhưng chưa đạt bản cuối; `error-unavailable.json` envelope lỗi minh họa. Foundation chưa có request upload/review, nên không tạo payload endpoint giả.

Sinh lại examples sau đổi fixtures bằng `uv run --project backend --locked python scripts/generate_examples.py`. Export schema 1.0.0 độc lập app 0.1.0; quy tắc breaking/version ở [data contracts](../docs/architecture/data-contracts.md).

## App 0.12.0 — optional local Paddle engine

The readiness and capabilities provider_mode enum additionally accepts
`paddleocr`, a startup-selected invoice-only Local OCR experiment (#242).
The upload/reprocess Local-vs-Gemini request contract and persisted product
schema versions are unchanged. Existing Tesseract mode remains available.
See [CPU profile](../pipeline/paddle/README.md#select-the-experimental-local-engine-242).
