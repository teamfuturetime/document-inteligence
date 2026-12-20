# EX-12 / #140 — integrated-main acceptance matrix

Fresh app source **`c7539ed02163925fe171324e690d06c606273321`**, detached clean
`.worktrees/issue-140-main-c7539ed0`; harness **`0c5e728351ac54fdf6db75aa6374ad9856f6c229`**,
existing branch/worktree140. App/harness dirty=false trong full capture.
Owner cho phép integrated execution sau PR260 MERGED; source main đủ năm formats.
[Fresh report: source/IDs/hashes/tools/commands/visual/limits](../reports/export-acceptance-140-sync-c7539ed0.md).
Technical execution complete; reviewer/Owner acceptance và packet delivery PENDING.

Preliminary app/harness82db59e và matrix ở commitc9461ff là lịch sử, giữ nguyên
[preliminary report](../reports/export-acceptance-140-2026-12-20.md) và packet82db.
Không dùng evidence lịch sử làm fresh result. Task merge main qua0c5e728;
production source không sửa. Không reset/rebase/force-push/tạo lại task worktree.

Capture pin appc753/harness0c5e; sau đó task fast-forward remote a6d3db2a/baseb60414bb,
chỉ kế thừa Android-only #273, không đổi web/backend/pipeline/export source.
[Report9dce](../reports/export-acceptance-140-integrated-9dce3c0.md) giữ nguyên lịch sử;
không đổi app/harness SHA trong sidecars để khớp HEAD mới. Final PR CI theo docs HEAD.

## Dependency snapshot sau integrated execution

| Issue | Implementation/merge | Integrated CI | Acceptance riêng |
| --- | --- | --- | --- |
|133|PR233,5f3ff5f|[50504369239](https://github.com/teamfuturetime/document-inteligence/actions/runs/50504369239) SUCCESS|Issue OPEN, chưa có comment nghiệm thu tích hợp; không coi đã nghiệm thu|
|135|PR236,72139f6|[50525545792](https://github.com/teamfuturetime/document-inteligence/actions/runs/50525545792) SUCCESS|CLOSED; comment nghiệm thu tích hợp riêng đã đọc|
|137|PR250,6afe188|[50606011093](https://github.com/teamfuturetime/document-inteligence/actions/runs/50606011093) SUCCESS|Issue OPEN, chưa có comment nghiệm thu tích hợp; không coi đã nghiệm thu|
|139|PR260 MERGED,9dce3c0|[50650914431](https://github.com/teamfuturetime/document-inteligence/actions/runs/50650914431) SUCCESS7/7|Issue OPEN; acceptance riêng PENDING, không coi merge là acceptance|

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

## Traceability: fresh integrated-main actuals

Tất cả actuals dưới đây là execution mới trên appc753/harness0c5e (both clean).
Runtime root `runtime/verification/export-140/fresh-c7539ed0/`; native/auth/autosave
và Google-synthetic outputs tách riêng. Full app gates tại checkout140-main-c7539ed0
`runtime/verification/export-140-sync/`. Native scenarios, HTTP doubles và
TestClient fault injection được phân biệt; không claim tất cả negatives là native.
Report fresh trên có27hashes/6sample identities/12PDF hashes; historical matrix ở
c9461ff và preliminary report không bị gọi là fresh main execution.

| Requirement | Sample/scenario | Harness/track | Expected | Actual/evidence | Source/status |
| --- | --- | --- | --- | --- | --- |
| MVP-06 happy path v1 | hoa_don_007 PNG/JPEG/PDF | invoice.spec.ts, native Tesseract/browser/SQLite | UI edit/save/confirm/download JSON,XLSX,DOCX,PNG,PPTX đúng revision | PASS:3native invoice variants x5UI files; fresh-c7539ed0/native | appc753 / harness0c5e / PASS |
| MVP-06 application | fixture_001.png | application.spec.ts, native Tesseract/browser/SQLite | Đủ7fields, ID0 đầu,5formats | PASS:7fields/leading-zero ID x5UI files; fresh-c7539ed0/native | appc753 / harness0c5e / PASS |
| MVP-06 v2 | HD04.png + reviewed rows | gemini.mock.ts, Google transport synthetic/backend/SQLite thật | Đủ21headers/tám fields mỗi item, duplicate/order/null/zero/decimal | PASS:21headers/3items x5UI files; fresh-c7539ed0/google-synthetic | appc753 / harness0c5e / PASS |
| DATA-01 provenance | Cả ba loại | export evidence sidecars | Phân biệt native/synthetic transport, document/run/revision/source/hashes | PASS:27sidecars with explicit track/source/hash; source_dirty=false | appc753 / harness0c5e / PASS |
| JSON fidelity | Canonical UI download | ProductExportArtifact validation + existing UI comparisons | Parse/schema/data/metadata persisted confirmed | PASS:5UI canonical JSON schema validations + persisted UI values/identity | appc753 / harness0c5e / PASS |
| XLSX fidelity | V1/application/v2 | xlsx-download.ts + openpyxl | Cells/types/order/all9metadata, null/empty/exact monetary text | PASS:5workbooks full cells/types/order/9metadata; renderer edge cases separately | appc753 / harness0c5e / PASS |
| DOCX fidelity | V1/application/v2 | docx-download.ts + python-docx | All fields/tables/paragraphs/metadata, E encoding exact | PASS:6DOCX exact package readbacks, including original manual long download | appc753 / harness0c5e / PASS |
| PPTX fidelity | V1/application/v2/long | pptx-download.ts + python-pptx | 16:9/editable/order/continuation/sentinel/allmetadata | PASS:6PPTX exact readbacks/74slides/continuation/sentinel | appc753 / harness0c5e / PASS |
| PNG integrity | V1/application/v2 | png-download.ts + Pillow | RGB1600wide,budget/integrity; decode không là text oracle | PASS:5RGB PNG1600wide; heights1686/1914/6580; no lossless-text claim | appc753 / harness0c5e / PASS |
| Receipts | Mỗi UI export | history sidecar | Đúng format/run/revision; server generation event, không browser-save proof | PASS:27matching format/run/revision receipts; server generation semantics only | appc753 / harness0c5e / PASS |
| Owner/401 expiry | Two users/expired session | auth.spec.ts native + binary API TestClient | Không file foreign/unauth, error envelope, không replay | PASS:auth9 browser + binary owner/expiry TestClient matrix; backend-full.log | appc753 / harness0c5e / PASS |
| MVP-05 draft/invalid | Draft/missing required field | ReviewPanel.export + binary API guards | Không renderer/attachment/success receipt | PASS:frontend343 + binary snapshot guards; backend-full.log | appc753 / harness0c5e / PASS |
| Dirty/busy/rows | Unsaved/save/confirm/export/edit/add/delete/restore | Component matrices + autosave browser | Không export unsaved; locks và one same-turn request | PASS:component row/busy/duplicate matrices + autosave11 | appc753 / harness0c5e / PASS |
| Stale snapshot | Run/revision mismatch/concurrent save | API guards/concurrency TestClient + browser conflict | 409 trước render; accepted detached snapshot giữ revision | PASS:real browser409/native verify20+26 + detached snapshot TestClient matrix | appc753 / harness0c5e / PASS |
| Faults | Render/serialization/receipt insert/rollback | test_export_xlsx_v2_api.py + JSON export fault tests | Không partial/error-envelope attachment hoặc success receipt khi rollback fail | PASS:export_receipts + v2 renderer/encoder/insert/rollback fault cases, TestClient | appc753 / harness0c5e / PASS |
| Lost ACK | Receipt commit ACK loss | Existing fault injection matrix | Có thể receipt persisted dù HTTP fail; không exactly-once claim | PASS:lost-ACK permits persisted receipt with HTTP500; existing matrix executed | appc753 / harness0c5e / PASS |
| Long text | Application15980W+sentinel | application.spec.ts + Office readback/render | Không truncate, continuation giữ sentinel | PASS:15980W+sentinel; longDOCX18pages/PPTX58slides | appc753 / harness0c5e / PASS |
| PNG overflow | Cùng confirmed long revision | Real Pillow/browser application | 422,no file/receipt, Word/Excel manual, không auto fallback | PASS:real Pillow422,no PNG attachment/receipt or auto request; manual DOCX action | appc753 / harness0c5e / PASS |
| Session/context | Disconnect/logout/document/run change | API/component + readiness/png/pptx browser doubles | Abort/discard late bytes, không replay/retry | PASS:auth9/autosave11/component + explicit HTTP-double negative suites | appc753 / harness0c5e / PASS |
| Keyboard/themes | Desktop/mobile/light/dark | Existing keyboard/png/pptx/theme browser | Focus/cleanup/wrapping/no horizontal controls overflow | PASS:keyboard/theme/png/pptx suites; native browser29 overall | appc753 / harness0c5e / PASS |
| PNG visual | Toàn ảnh/items/footer/metadata | Agent xem panels từ UI PNG thật | Readability/no clipping/overlap; không OCR oracle | PASS:Codex viewed13PNG panels covering all5images/items/footer/metadata | appc753 / harness0c5e / PASS |
| PPTX visual | Toàn slides các UI samples | LibreOffice + bundled Noto Sans, agent xem toàn panels | No clipping/overlap, continuation/readability; tool/font logs | PASS:Codex viewed37panels containing74/74slides | appc753 / harness0c5e / PASS |
| DOCX visual | Toàn pages UI samples | LibreOffice Writer + agent xem panels | A4/layout/continued labels/readability | PASS:Codex viewed13panels containing25/25pages | appc753 / harness0c5e / PASS |
| Full validation | App mainc753 + explicit harness0c5e | AGENTS checks + native verify_product + all browser + Product CI | PASS/FAIL/SKIP đúng source; Windows symlink limitations giữ nguyên | LOCAL_FAIL:1189PASS/3FAIL/7SKIP; integrated main LinuxCI1199PASS, no skip/fail | appc753 / LOCAL_FAIL + main CI_PASS |
|Final main execution|Exact main chứa đủ dependencies|Clean app checkout + explicit harness SHA|Ancestry/integrated CI/provenance + fresh execution|PASS:PR260 MERGED, ancestors verified, mainCI7/7 + fresh 27files/63panels|appc753 / harness0c5e / PASS|
|Owner/reviewer acceptance|Final PR HEAD + fresh packet|Trí/Tùng review; dependency decisions separate|Human decision và reviewer access evidence|PENDING:review/packet delivery;133/137/139 acceptance riêng|Không tự merge/đóng issues|

## Evidence handoff

Reports commit matrix/results/source/sample IDs/hashes/commands/software/findings;
runtime uploads/DB/logs/files/PII không commit. Chuẩn bị sanitized synthetic evidence
packet và checksum manifest trong runtime; reviewer nhận qua cơ chế GitHub Actions
artifact nếu workflow hiện hành có upload, hoặc GitHub PR attachment do Owner tải
lên từ packet local. Không sửa workflow/settings hoặc tự upload lên dịch vụ mới.
Nếu chưa có attachment/artifact URL, ghi handoff PENDING, không coi local locator là
reviewer đã có đủ packet. Không bịa human sign-off/Office compatibility. Không đổi
gates84/85, đóng140/128 hoặc bắt đầu141.
