# #85 — coverage audit, candidate dependencies và preparation

Thảo (`thao-181`), Codex hỗ trợ, ngày21/12/2026. Base/main đã fetch:
`3ddf4cd605c35af8c502aabceb054d26cd2602cc`. **Final acceptance: BLOCKED**.
Đây là continuation preparation theo Owner trong khi [PR277/#141](https://github.com/teamfuturetime/document-inteligence/pull/277)
chờ review, không phải candidate freeze, final acceptance hoặc quyền mở phase/holdout.
Reviewers hiện hành: congtri2103 (Trí), canhtungdz (Tùng); không request Quang.

Đã đọc AGENTS/README/CONTRIBUTING, scope/contracts, ADR0008/0012, protocol
[#76](../testing/local-web-acceptance.md), issues76/81–85 cùng comments, PR120 và
R120-01, PR89/126/127/168/195/196/205, reports hiện hành và GitHub review/CI.
Root `minhthao@760ccdcc` có thay đổi riêng, giữ nguyên. Remote branch cũ
`test/85-web-local-acceptance@e4ca44de` và evidence cũ không reset/tạo lại.
Continuation dùng worktree `.worktrees/issue-85`, branch `docs/85-web-local-audit`
từ main. Không lấy source PR277 chưa merge vào branch85.

## Candidate/dependency matrix tại thời điểm audit

| Gate | Trạng thái thực tế, implementation/review/CI | Phần còn thiếu cho85 |
| --- | --- | --- |
| #76 | PR90 đã merge `ef08fba1`; [quyết định nghiệm thu](https://github.com/teamfuturetime/document-inteligence/issues/76#issuecomment-7385343282). Protocol dev/validation/freeze/holdout đã có; numeric quality target OPEN. ADR0012 cho Android song song, không gỡ native/quality/release gates. | Owner quyết định quality/ngoại lệ cụ thể theo protocol, không tự đặt target hoặc coi UI correction là machine accuracy. |
| #81 recognition | Issue CLOSED bởi canhtungdz ngày19/12 `14:35:53Z`. PR195 merge `70a89b2e`, [integrated CI50465994021](https://github.com/teamfuturetime/document-inteligence/actions/runs/50465994021) SUCCESS; Tuấn approve raw paired validation. PR196 merge `a5384f90`, [CI50497117868](https://github.com/teamfuturetime/document-inteligence/actions/runs/50497117868) SUCCESS; PR205 geometry verifier merge `986770ae`, [CI50501649220](https://github.com/teamfuturetime/document-inteligence/actions/runs/50501649220) SUCCESS. | Chưa tìm thấy formal freeze/Owner production decision trong các sources/comments/reviews đã đọc. Review195 và report vẫn dành freeze/latency trade-off cho Owner. Issue closure không tự chứng minh freeze. |
| #82 extraction | Issue OPEN. PR89 hiện **CLOSED, NOT MERGED**, HEAD `b56ea1af`; không dùng body cũ còn ghi Draft như trạng thái hiện tại. Handoff chỉ template/protocol, chưa root-cause RED/paired candidate acceptance. | Nhận frozen recognition source/tokens; owner82 chốt fix hoặc no-change có evidence, tích hợp và nghiệm thu riêng. Không tự ghép branch89. |
| #83 confidence | OPEN. PR127 merged `37408b3e`, [integrated CI48138237914](https://github.com/teamfuturetime/document-inteligence/actions/runs/48138237914) SUCCESS. Tuấn re-approve tooling sau R127-01/02. Production threshold0.5 không đổi. | Actual profiling/support/policy decision trên đúng candidate sau82, freeze/review; synthetic cached selector tests không thay candidate quality. |
| #84 stability | OPEN. PR126 merged `edc0b7fc`, [integrated CI48129664346](https://github.com/teamfuturetime/document-inteligence/actions/runs/48129664346) SUCCESS. Tuấn approve baseline scope, không final candidate. Native/restore evidence có source f54e180/3e74d32 riêng. | Integrated frozen81–83 SHA, candidate-specific native local/session/worker/restore/error-path rerun, platform gaps và quyết định acceptance84. Baseline không thay rerun cuối. |
| #85 preparation | PR120 merged `bda75583`, [integrated CI48115281628](https://github.com/teamfuturetime/document-inteligence/actions/runs/48115281628) SUCCESS. Tuấn approve exactHEAD `e4ca44de` cho preparation;85 đã được mở lại sau đóng sớm khi merge. | Final integrated-candidate browser/visual packet,84 acceptance, Trí/Tùng review thực và Owner sign-off. Giữ OPEN/BLOCKED. |

PSM4 là **đề xuất recognition** từ [validation report](ocr-recognition-2026-12-18/README.md),
không phải production candidate được agent chọn. [Native compatibility](ocr-recognition-native-2026-12-18.md)
kiểm cả PSM6/4 riêng; không freeze toàn extraction/confidence stack. Production
[PipelineConfig](../../pipeline/src/document_pipeline/config.py) hiện PSM6, rotation0,
scale1.0, autocontrast=false, minimum_field_ocr_score0.5, config1.1.0/hash
`3615bd047d1f1e3897482040368f991002d12cfc9bc2e8a9591e871308d1b5ff`.
Không đổi config/model/provider để chạy preparation. Paddle research/experiments
không thay Tesseract candidate của85; không gộp các feature branches.

## R120-01: đã được downstream giải quyết, không thêm test trùng

[Review thread](https://github.com/teamfuturetime/document-inteligence/pull/120#discussion_r4844396616)
đã defer P3 về direct identity assertions, không phải product defect đã tái hiện.
`git blame` và `git show 981b937b` xác nhận canhtungdz bổ sung bảy dòng assertions
qua [PR168](https://github.com/teamfuturetime/document-inteligence/pull/168), actual
merge `9e39eedf374d858fd4b76cab625d90f3c32158c6`,
[integrated CI49872080824](https://github.com/teamfuturetime/document-inteligence/actions/runs/49872080824) SUCCESS.
Không nhận đây là implementation mới của Thảo/task85 hiện tại.

| Suite hiện hành tại base3ddf4cd6 | Oracle đọc thực từ browser Download |
| --- | --- |
| [invoice.spec.ts](../../frontend/e2e/invoice.spec.ts) | PNG/JPEG/PDF: `exported.document_id == doc.document_id`, `run_id == detail.run.run_id`, `revision == detail.review.revision`, artifact và persisted review đều confirmed; data và immutable prediction vẫn kiểm. |
| [application.spec.ts](../../frontend/e2e/application.spec.ts) | Cùng bốn identity/status checks so document/detail persisted, bảy fields/leading-zero ID/null/reload và prediction giữ nguyên. run/revision assertions đã có từ PR120; document_id/confirmed được thêm ở981b937b. |
| [export-evidence.ts](../../frontend/e2e/export-evidence.ts) | PR262 bổ sung lưu canonical Download, hash/schema/headers/URL/query và matching receipt; chỉ sidecar, không export replay. Receipt là server-generation, không client-save proof. |

R120-01: **COVERED/INTEGRATED** theo source/ancestry và execution provenance ở140/CI;
không tự thay trạng thái thread cũ hoặc đóng85. Chưa phát hiện gap assertion này cần
regression mới; không viết mirror test hoặc bịa defect để tạo commit.

## Coverage web-local: cái đã có khác final candidate acceptance

| Requirement / scenario | Harness hiện có | Attribution và phần còn thiếu |
| --- | --- | --- |
| O1/P1, PNG/JPEG/PDF upload/native OCR | invoice.spec.ts; e2e_backend.py; native verify_product | Tesseract/backend/SQLite thật. Four native browser workflows gồm application đã có ở120/140; final candidate rerun BLOCKED. |
| O1/R1, invoice/application/source evidence | application.spec.ts; SourcePreview tests | Đủ5/7legacy fields, source image/PDF preview và evidence IDs; không dùng v2 synthetic Google để thay native Local. |
| P1, text/boxes/frame/geometry | source-geometry.ts; pipeline/tests/test_pipeline.py::test_preprocessing_rotations_project_to_source; SourcePreview.test.tsx | Browser so natural dimensions/viewBox/spans và raster–SVG transform; selected invoice_number/full_name. Unit projection kiểm rotation0/90/180/270, scale1.5; không nhận là browser candidate rotation/scale. Final manual review theo transform candidate thực: BLOCKED. |
| Desktop/mobile/zoom | source-geometry.ts; keyboard-review.spec.ts | 1280/390×100/150/200%, kiểm raster tăng kích thước thật từ100% baseline (R120 zoom fix); screenshot helper chỉ lưu zoom100%. DOM geometry không tự thành visual sign-off ở mọi field/zoom. |
| Null edit/save/reload | invoice/application specs; auth.spec.ts; ReviewPanel tests | Native image→OCR rồi scripted correction; explicit reviewed-null không prediction fallback. Không gọi correction là OCR accuracy. |
| Autosave ACK ordering/CAS409/manual recovery | frontend/autosave-e2e/autosave.spec.ts; ReviewPanel tests; native invoice stale PUT409 | Autosave riêng dùng inference doubles/backend workflow; CAS native được tách. Không gọi toàn bộ autosave suite là native OCR. |
| Late ACK/cancel/no replay | readiness.spec.ts; auth.spec.ts; download.session.test.ts | HTTP holds/doubles và native-session backend phối hợp; ghi injected transport riêng, không tuyên bố native outage. |
| Disconnect/reconnect/capabilities | readiness.spec.ts; frontend/src/lib/readiness.test.tsx | Controlled HTTP state transitions, abort/discard stale response; không suy thành stability84 hoặc network SLA. |
| Session401/owner cleanup | auth.spec.ts; readiness.spec.ts; backend ownership tests | Native session/cookie/SQLite có real Tesseract; held ACK/verification responses là injection tường minh. |
| Latest persisted confirm/export/history | invoice/application/auth; test_export_snapshot/receipts/concurrency | Owner/latest/run/revision/confirmed guards, history old run chỉ đọc; all-format140 chỉ hỗ trợ phần export, không toàn85. |
| B1/B2/N1/H1 stability/restore/worker | PR126/report84; backend restore/worker tests | Baseline và fault tests giữ attribution. Integrated frozen candidate + acceptance84 vẫn BLOCKED. |
| Keyboard/errors/mobile | keyboard-review.spec.ts; error-guidance.spec.ts | Existing HTTP/inference doubles; không viết lại feature hoặc gọi chúng native OCR. |

## Reuse140/141 và ranh giới evidence

[Matrix140](../testing/export-acceptance-140.md) và
[report c753](export-acceptance-140-sync-c7539ed0.md) có app
`c7539ed02163925fe171324e690d06c606273321`, harness
`0c5e728351ac54fdf6db75aa6374ad9856f6c229`, clean lúc capture. Tái sử dụng native
four workflows, identity/null/CAS/geometry regression, receipt/download/readback và
source screenshots với đúng nguồn. Google v2 dùng synthetic transport; font/render
faults có doubles.27files/63panels export không thay source-preview/final85 visual.
Packet140 delivery và human sign-off vẫn PENDING; local locator không reviewer-accessible.

PR262 đã merge `a172ebec`, finalHEAD `87e833c0`; finalCI50663436308 và integrated
50664405231 SUCCESS. [PR277](https://github.com/teamfuturetime/document-inteligence/pull/277)
vẫn OPEN, HEAD9b520281/base3ddf4cd6, reviews=[] tại audit; request Trí/Tùng,
[CI50734962602](https://github.com/teamfuturetime/document-inteligence/actions/runs/50734962602)
SUCCESS7/7 (Linux1206tests, browser regressions). Chỉ kế thừa guidance/traceability
của141 qua link pinned [runbook](https://github.com/teamfuturetime/document-inteligence/blob/9b5202819b5d0addf9e944d7401068fdd365853c/docs/product/export-runbook.md),
không copy source chưa merge hoặc gọi docs walkthrough là browser execution.

Các CI integrated trong report được đối chiếu live GitHub API bằng exact merge SHA,
event push/main và completed/success; không phải lượt local mới của task85.
Final CI của continuation ghi trong PR body/handoff sau commit, không tự tham chiếu
SHA của report đang tạo. Historical baseline120/140 giữ nguyên files/hashes.

## Preparation mới đã thực thi, không phải final candidate run

[Sanitized provenance JSON](../evidence/web-local-preparation-85-2026-12-21.json)
lưu provenance từ kết quả thực thi: source/harness SHA, dirty state, model/config/rules/runtime,
sample hashes/frame, check names, raw-report hashes và ba screenshot hashes.
Native capture **trước sửa docs**, app/harness đều main3ddf4cd6, dirty=false.
Python3.14.5/Pillow12.3.0/Pydantic2.13.5, WindowsAMD64/CPU; Tesseract5.5.0.20241111,
models revision87416418657359cb625c412a48b6e1d6d41c29bd, vie/eng hashes trong JSON.
Không tải model mới, không đổi PSM6/config/rules/confidence, Google tắt rõ ràng.

Samples native có sẵn: hoa_don_007.png
(`e3aedcd764f7466491623de17437031ecc532a67e0fea2f009a30fadd7898969`),
application fixture_001.png
(`24ba90c5dda99ac26be951a1ec8d949af552e0d1ef5d60dbe2dfc9087b60c800`),
PDF hoa_don_007.pdf
(`36639ed1d790f7b0af76ab846c147289912b60498ef2a1e7e09a89c3abddf43a`).
Đây là workflow smoke trên mẫu synthetic, không dev/validation selection hoặc test
holdout. Temp DB của verifier tách hoàn toàn DB/uploads của người dùng.

Máy chưa có uv trên PATH. `PY` dưới đây là existing
`../issue-140/backend/.venv/Scripts/python.exe`; set `PYTHONUTF8=1`,
`PYTHONPATH=<worktree85>/backend/src;<worktree85>/pipeline/src`,
`DOCINTEL_GEMINI_ENABLED=false`, `DOCINTEL_TESSDATA_DIR` tới existing models qua
ignored junction `runtime/models`. Đã xác minh docintel ROOT là85; không nhận đây
là đã chạy uv locked/setup mới. Frontend dùng existing identical-lock node_modules
qua ignored junction, Node26.13.0/npm11.20.0 khác pins24.16.x/11.13.x; local checks
là compatibility smoke. Pin-specific validation do final Product CI ghi riêng.

| Actual command/check | Kết quả / giới hạn |
| --- | --- |
| `PY scripts/verify_product.py --output runtime/verification/web-85-audit/native-local.json` | PASS20, real Tesseract/SQLite/HTTP TestClient workflow; không browser. Raw report SHA256 `ab0810c44dba56e3c30093fca7b7c092391a484174ddf5d8dcc4fb178e92524e`. |
| `PY scripts/verify_product.py --auth-mode session --output runtime/verification/web-85-audit/native-session.json` | PASS26, gồm controlled notification failure; không human sign-off. SHA256 `2aa7599044fd5482ff9fbeb60dd5b2c6eb9e550f407bb9c5fe1ee0cadd5c5a46`. |
| `npm.cmd --prefix frontend run contracts:check`, `typecheck`, `lint`, `format:check` | PASS cả4, không source changes. |
| `npm.cmd --prefix frontend test`; `npm.cmd --prefix frontend run build` | PASS343tests/23files và build. |
| `PY -m ruff check backend scripts pipeline`; `PY -m ruff format --check backend scripts pipeline`; `PY scripts/generate_contracts.py --check` | PASS lint/format211files/contracts29; không sửa generated hoặc source. |
| `PY scripts/check_repository.py`; `git diff --check` / staged check | PASS233Markdown/config/YAML/Action refs; sẽ kiểm lại final docs trước commit. |
| Local browser regression/auth/autosave mới | NOT RUN trong local task85. Existing140 và CI277 giữ attribution; final continuation CI chạy các suites riêng theo workflow, cập nhật đúng HEAD ở PR. |
| Full local backend/pipeline + evaluation/fixture replay mới | NOT RUN cho docs-only delta; không lặp full suite đã có trên source tương đương. Final PR Product checks vẫn bắt buộc, không workflow/path-filter changes. |
| Candidate acceptance/holdout/quality benchmark | BLOCKED / NOT RUN. Không tune OCR hoặc đọc kết quả holdout để chọn config. |

Agent đã **thực sự xem** ba ảnh source-preview có sẵn từ140, không suy từ DOM:
PDF1280px, JPEG390px, application390px, đều zoom100%. Paths/hashes ở JSON; creation
appc753/harness0c5e, không fresh screenshot85. Selected invoice-number/full-name
highlights nằm trên nhãn/giá trị tương ứng trong các vùng đã xem, controls nằm trong
source-panel crop. Không xác nhận toàn viewport/mọi field/mobile legibility/zoom150–200
hoặc rotation khác0. Geometry assertions nhiều zoom vẫn là automated coverage,
không thay thao tác xem trực tiếp. Final visual trên candidate thực: BLOCKED.

Logs/raw reports ở `runtime/verification/web-85-audit/` ignored; sanitized JSON trong
Git có thể review, raw local paths chưa là packet đã bàn giao. Không commit DB,
cookies, uploads hoặc model weights. Không thêm tests chỉ để kiểm nội dung Markdown.

## Quyết định cần đúng người phụ trách

1. Owner/nhóm trưởng ghi formal recognition freeze hoặc no-change decision: source,
   config/hash/PSM, model/rules versions, latency trade-off và người chấp thuận;
   làm rõ closure81 đã bao gồm quyết định nào, không yêu cầu xác nhận chung chung.
2. Owner82 chốt frozen-token extraction fix/no-change và nơi nhận handoff khi89
   đã closed/unmerged;83 profiling/policy phải bám candidate đó. Không yêu cầu Quang
   review85 hoặc tự gỡ acceptance của các dependency.
3. Owner84 hoàn tất integrated candidate stability packet và acceptance còn thiếu.
   Sau đó mới xác định exact integrated SHA để chạy final85/browser/visual và
   review Trí/Tùng. Quality/holdout vẫn theo76; **không chạy holdout trong task này**.

Không có reproduction product defect mới trong phạm vi audit. Không thay production
code/tests/contracts/dependencies hoặc candidate; không merge/đóng85/84/40. Final
acceptance85 **BLOCKED**, dù native smoke hoặc CI preparation PASS.
