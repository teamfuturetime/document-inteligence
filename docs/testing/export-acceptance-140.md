# EX-12 / #140 — matrix trước execution

Owner cho phép preliminary trong khi139/PR260 chờ tích hợp. Branch
`test/140-export-acceptance` từ integrated feature HEAD
`f7099eaa0a143dc8d3ac14606f7a5e2a31ef9cac`, chứa main
`66d7951dccecf47bd5082e04a712093506d8f62e`. App code không sửa; harness SHA/diff
ghi theo mỗi execution. **Final integrated-main acceptance PENDING** đến khi main
chứa139; không dùng synthetic PR merge SHA làm integrated main.

## Dependency snapshot trước chạy

| Issue | Implementation/merge | Integrated CI | Acceptance riêng |
| --- | --- | --- | --- |
|133|PR233,5f3ff5f|[50504369239](https://github.com/teamfuturetime/document-inteligence/actions/runs/50504369239) SUCCESS|Issue OPEN, chưa có comment nghiệm thu tích hợp; không coi đã nghiệm thu|
|135|PR236,72139f6|[50525545792](https://github.com/teamfuturetime/document-inteligence/actions/runs/50525545792) SUCCESS|CLOSED; comment nghiệm thu tích hợp riêng đã đọc|
|137|PR250,6afe188|[50606011093](https://github.com/teamfuturetime/document-inteligence/actions/runs/50606011093) SUCCESS|Issue OPEN, chưa có comment nghiệm thu tích hợp; không coi đã nghiệm thu|
|139|PR260 OPEN,f7099ea|Chưa integrated main CI; PR CI50620631209 SUCCESS|PENDING review/integration; Owner cho preliminary140|

Các CI trên là dependency evidence lịch sử, không phải execution140. Reviewer theo
Owner: congtri2103/Trí và canhtungdz/Tùng, thay phân công cũ. Không nhận review thay họ.

## Coverage audit và bổ sung có mục đích

Tái sử dụng native invoice/application/browser và synthetic Google suites, helpers
XLSX/DOCX/PNG/PPTX, API snapshot/fault/session matrices, component row locks và
Playwright auth/autosave/disconnect. Khoảng trống: UI JSON chưa được lưu thành
canonical artifact bền vững; receipts/transport evidence chưa thống nhất cả năm
formats; XLSX browser helper chỉ so một phần metadata. Bổ sung evidence sidecar,
full metadata assertions và config tách app checkout/harness cho exact-main run.
Không xây framework thay thế hoặc sửa production renderer.

## Traceability và expected trước execution

App source chuẩn bị f7099ea; harness checkout/diff sẽ ghi trong packet. Trước chạy,
actual/evidence **NOT RUN** cho mọi dòng dưới. Sau chạy, report phải ghi actual,
source SHA, commands/exit codes, packet locator/hash; không suy từ historical CI.

| Requirement | Sample/scenario | Harness/track | Expected | Actual/evidence | Source/status |
| --- | --- | --- | --- | --- | --- |
|MVP-06 happy path v1|hoa_don_007 PNG/JPEG/PDF|invoice.spec.ts, native Tesseract/browser/SQLite|UI edit/save/confirm/download JSON,XLSX,DOCX,PNG,PPTX đúng revision|NOT RUN|f7099ea / NOT RUN|
|MVP-06 application|fixture_001.png|application.spec.ts, native Tesseract/browser/SQLite|Đủ7fields, ID0 đầu,5formats|NOT RUN|f7099ea / NOT RUN|
|MVP-06 v2|HD04.png + reviewed rows|gemini.mock.ts, Google transport synthetic/backend/SQLite thật|Đủ21headers/tám fields mỗi item, duplicate/order/null/zero/decimal|NOT RUN|f7099ea / NOT RUN|
|DATA-01 provenance|Cả ba loại|export evidence sidecars|Phân biệt native/synthetic transport, document/run/revision/source/hashes|NOT RUN|f7099ea / NOT RUN|
|JSON fidelity|Canonical UI download|ProductExportArtifact validation + existing UI comparisons|Parse/schema/data/metadata persisted confirmed|NOT RUN|f7099ea / NOT RUN|
|XLSX fidelity|V1/application/v2|xlsx-download.ts + openpyxl|Cells/types/order/all9metadata, null/empty/exact monetary text|NOT RUN|f7099ea / NOT RUN|
|DOCX fidelity|V1/application/v2|docx-download.ts + python-docx|All fields/tables/paragraphs/metadata, E encoding exact|NOT RUN|f7099ea / NOT RUN|
|PPTX fidelity|V1/application/v2/long|pptx-download.ts + python-pptx|16:9/editable/order/continuation/sentinel/allmetadata|NOT RUN|f7099ea / NOT RUN|
|PNG integrity|V1/application/v2|png-download.ts + Pillow|RGB1600wide,budget/integrity; decode không là text oracle|NOT RUN|f7099ea / NOT RUN|
|Receipts|Mỗi UI export|history sidecar|Đúng format/run/revision; server generation event, không browser-save proof|NOT RUN|f7099ea / NOT RUN|
|Owner/401 expiry|Two users/expired session|auth.spec.ts native + binary API TestClient|Không file foreign/unauth, error envelope, không replay|NOT RUN|f7099ea / NOT RUN|
|MVP-05 draft/invalid|Draft/missing required field|ReviewPanel.export + binary API guards|Không renderer/attachment/success receipt|NOT RUN|f7099ea / NOT RUN|
|Dirty/busy/rows|Unsaved/save/confirm/export/edit/add/delete/restore|Component matrices + autosave browser|Không export unsaved; locks và one same-turn request|NOT RUN|f7099ea / NOT RUN|
|Stale snapshot|Run/revision mismatch/concurrent save|API guards/concurrency TestClient + browser conflict|409 trước render; accepted detached snapshot giữ revision|NOT RUN|f7099ea / NOT RUN|
|Faults|Render/serialization/receipt insert/rollback|test_export_xlsx_v2_api.py + JSON export fault tests|Không partial/error-envelope attachment hoặc success receipt khi rollback fail|NOT RUN|f7099ea / NOT RUN|
|Lost ACK|Receipt commit ACK loss|Existing fault injection matrix|Có thể receipt persisted dù HTTP fail; không exactly-once claim|NOT RUN|f7099ea / NOT RUN|
|Long text|Application15980W+sentinel|application.spec.ts + Office readback/render|Không truncate, continuation giữ sentinel|NOT RUN|f7099ea / NOT RUN|
|PNG overflow|Cùng confirmed long revision|Real Pillow/browser application|422,no file/receipt, Word/Excel manual, không auto fallback|NOT RUN|f7099ea / NOT RUN|
|Session/context|Disconnect/logout/document/run change|API/component + readiness/png/pptx browser doubles|Abort/discard late bytes, không replay/retry|NOT RUN|f7099ea / NOT RUN|
|Keyboard/themes|Desktop/mobile/light/dark|Existing keyboard/png/pptx/theme browser|Focus/cleanup/wrapping/no horizontal controls overflow|NOT RUN|f7099ea / NOT RUN|
|PNG visual|Toàn ảnh/items/footer/metadata|Agent xem panels từ UI PNG thật|Readability/no clipping/overlap; không OCR oracle|NOT RUN|f7099ea / NOT RUN|
|PPTX visual|Toàn slides các UI samples|LibreOffice + bundled Noto Sans, agent xem toàn panels|No clipping/overlap, continuation/readability; tool/font logs|NOT RUN|f7099ea / NOT RUN|
|DOCX visual|Toàn pages UI samples|LibreOffice Writer + agent xem panels|A4/layout/continued labels/readability|NOT RUN|f7099ea / NOT RUN|
|Full validation|Harness branch|AGENTS checks + native verify_product + all browser + Product CI|PASS/FAIL/SKIP đúng source; Windows symlink limitations giữ nguyên|NOT RUN|f7099ea / NOT RUN|
|Final main gate|Exact main chứa đủ dependencies|Clean separate app checkout + explicit harness SHA/diff|Ancestry/integrated CI/provenance + final execution|PENDING PR260 merge|main66d7951 / PENDING|

## Evidence handoff

Reports commit matrix/results/source/sample IDs/hashes/commands/software/findings;
runtime uploads/DB/logs/files/PII không commit. Chuẩn bị sanitized synthetic evidence
packet và checksum manifest trong runtime; reviewer nhận qua cơ chế GitHub Actions
artifact nếu workflow hiện hành có upload, hoặc GitHub PR attachment do Owner tải
lên từ packet local. Không sửa workflow/settings hoặc tự upload lên dịch vụ mới.
Nếu chưa có attachment/artifact URL, ghi handoff PENDING, không coi local locator là
reviewer đã có đủ packet. Không bịa human sign-off/Office compatibility. Không đổi
gates84/85, đóng140/128 hoặc bắt đầu141.
