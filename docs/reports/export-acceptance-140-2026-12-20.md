# EX-12 / #140 — preliminary export acceptance

PR [#262](https://github.com/teamfuturetime/document-inteligence/pull/262), parent128.
**Preliminary branch verification hoàn tất; final integrated-main acceptance PENDING.**
Owner cho bắt đầu khi139/PR260 chưa tích hợp. Không tự merge260, đóng140/128 hoặc
bắt đầu141; không thay gates84/85 hoặc nhận reviewer/human sign-off thay người khác.

## Source, dependency và phạm vi

Worktree `.worktrees/issue-140`, branch `test/140-export-acceptance`, từ feature139
`f7099eaa0a143dc8d3ac14606f7a5e2a31ef9cac`, đã chứa main
`66d7951dccecf47bd5082e04a712093506d8f62e`. **Execution checkout/app/harness thực tế:
`82db59e3ab5dfcbbba6f7972afc0b00e86b55465`, source_dirty=false** trong mọi sidecar và
native verifier. Production paths backend/src, pipeline/src, frontend/src và
contracts không khác f7099ea; chỉ test helpers/config/matrix được bổ sung. Đây là
clean feature checkout, không clean integrated main. Final report HEAD/CI ghi trên PR.

[Matrix được commit trước full execution](../testing/export-acceptance-140.md)
ghi dependency implementation/merge/integrated CI/acceptance riêng.133/135/137 có
code và integrated CI SUCCESS;133/137 cònOPEN,135CLOSED có comment nghiệm thu riêng.
139/260 vẫnOPEN tại fetch sau preliminary; main66d7951 thiếu frontend PPTX139.
CI của branch/harness hoặc synthetic merge không thay được final main gate.

PR target main chứa inherited139 diff cho đến khi260 tích hợp. Chỉ diff
`f7099ea..82db59e` là coverage140:10files,295insertions/15deletions. Tái sử dụng
native invoice/application, Google synthetic, auth/autosave/negative suites và
XLSX/DOCX/PNG/PPTX readback; không thêm production renderer hoặc framework mới.

Khoảng trống đã bổ sung: lưu JSON tải qua UI, schema validation bằng
ProductExportArtifact, full9 XLSX metadata, sidecars transport/identity/hash/receipt
cho cả5formats. Manual DOCX sau PNG overflow được giữ/readback bằng chính download
đó, không gửi export mới. Config `playwright.export-acceptance.config.ts` cho phép
app checkout sạch tách harness qua DOCINTEL_ACCEPTANCE_APP_ROOT/explicit track.

## Execution mới và fidelity

**27 UI downloads gốc:** JSON5/XLSX5/DOCX6/PNG5/PPTX6. Năm samples đủ5formats:
invoice PNG/JPEG/PDF, application-short, invoice-v2. Application-long thêm hai file
DOCX/PPTX; canonical JSON của long case là request HTTP riêng, được ghi đúng source.
Không gọi long JSON API response là UI download thứ28.

Native invoice/application upload → Tesseract thật → scripted UI review/save/confirm
→ download. V2 dùng backend/SQLite/browser thật với **synthetic Google transport**,
không Google live/native inference. Không đưa gold vào inference hoặc gọi scripted
review/fixture metrics là benchmark AI. Mọi sample là synthetic được phép.

Canonical JSON được parse/schema-validate và đối chiếu UI-reviewed values/identity.
XLSX openpyxl kiểm toàn bộ cells/types/order và9metadata; DOCX python-docx kiểm
paragraphs/tables/soft-break fragments; PPTX python-pptx kiểm ordered sections/
shapes/tables/16:9/continuation. V2 đủ21headers và tám fields của cả ba items, giữ
duplicate000DUP/order/null/zero/Unicode/leading-zero0001.25000000 và exact integers.
Không float conversion/recompute/truncate/prediction fallback. UI ô rỗng lưu null
theo product normalization; empty-string/literal-null/exact-money edge cases được
kiểm riêng qua renderer suites, không nhận là native UI empty-string persistence.

Business identity/provenance so với canonical cùng document/run/revision. Timestamp
khác nhau giữa requests; DOCX manual có thể trước canonical JSON, nên kiểm timestamp
theo chính HTTP request đó. Không buộc exported_at của hai requests bằng nhau.

Mỗi sidecar kiểm MIME/canonical filename/query/no-store/requestID, binary nosniff,
đúng một receipt format/run/revision. **Receipt là server generation event, không
browser-save acknowledgement.** Không phát thêm export/retry/fallback trong helper;
chỉ GET history. Header whitelist không có cookie/credentials. PNG decode chỉ kiểm
RGB/integrity/1600wide/budget, không được gọi là lossless text decoder hoặc dùng OCR
lại làm oracle. PNG fidelity dùng visual dưới đây và mapping tests riêng.

## Fresh render và agent inspection

Render đúng hashes của original UI DOCX/PPTX, không dựng lại file từ JSON.
LibreOffice **24.2.7.2 420(Build:2)** trên Ubuntu24.04/WSL2 x86_64, isolated profile/
font cache trong runtime140; dùng portable binary138 read-only, không sửa settings
chung. Fontconfig resolved đúng bundled **Noto Sans2.008 Regular/Bold**:

- Regular SHA256 `b85c38ecea8a7cfb39c24e395a4007474fa5a4fc864f6ee33309eb4948d232d5`.
- Bold SHA256 `c976e4b1b99edc88775377fcc21692ca4bfa46b6d6ca6522bfda505b28ff9d6a`.

DOCX → writer_pdf_Export, PPTX → impress_pdf_Export, pdftoppm96DPI và pdftotext-bbox.
PDF fonts chỉ NotoSans Regular/Bold subset embedded; **không suy PDF embedding thành
PPTX embedded fonts**. PPTX chỉ đặt typeface; máy/engine khác có thể đổi layout.

Agent **Codex đã xem đủ63/63 panels**:13PNG panels phủ toàn bộ5ảnh gồm items/cuối ảnh/
metadata;13DOCX panels chứa25pages;37PPTX panels chứa toàn bộ74slides. Đây là fresh
execution140, không kế thừa visual33slides138 hoặc captures139 làm kết quả mới.

Trong samples chưa thấy clipping, overlap, tofu hoặc mất readability. Long request
15980W + ` KẾT_THÚC_139` đọc lại exact; sentinel nhìn rõ ở DOCX page17 và PPTX slide58.
DOCX long có18pages, lặp label/context header; trang18 có request_date + đủ metadata.
V2 DOCX item3 tiếp page3 có header dòng hàng; các cells giữ đủ label/value. PPTX
v2 cả ba items đều đủ tám fields trên các slides6/7/8, null labels/zero/decimal và
mã trùng rõ. PNG panels overlap100px là cách inspection, không product clipping.

PDF line-presence/word-bounds kiểm riêng: PPTX16:9 và margin36pt±2; DOCXA4/word bounds
trong page. NFC/whitespace folding chỉ dùng cho visibility, không data fidelity.
Package readback nối fragments đúng E(s) không trim/normalize để che dữ liệu mất.
**Không human sign-off, Microsoft Office/Google live/independent human visual QA.**

## Full validation và các lượt chưa đạt

Python3.14.5, Node24.16.0/npm11.13.0, Playwright1.64.1; actual Chromium/package/model/
config versions và hashes trong environment.json của packet. Tesseract
5.5.0.20241111; tessdata_fast revision87416418657359cb625c412a48b6e1d6d41c29bd:

- vie `79df64caf7bcfb2a27df5042ecb6121e196eada34da774956995747636d5bfa1`.
- eng `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2`.
- inference-config1.1.0 SHA256 `3615bd047d1f1e3897482040368f991002d12cfc9bc2e8a9591e871308d1b5ff`.

Frontend contracts/typecheck/lint/format/tests/build **336tests/21files PASS**, exit0
(precommit tree tương ứng82db59e; PR CI chạy lại source đã commit). Ruff check/format
193files, contracts29, data6+150, repository217 trước report/218 sau report, evaluator6
và frozen30 PASS/exit0.
Native verify_product mới20local/26session PASS, exit0, clean82db59e/source/model/config
được ghi trong reports. Full browser28, auth9, autosave11, Google synthetic2 **PASS**,
mỗi suite exit0; native happy exports/negative controls/session-no-replay đều chạy.

Full local backend/pipeline **1146PASS/3FAIL/7SKIP**, exit1 trong443.84s; không green.
Ba FAIL do WinError1314 tạo symlink ở android acceptance/storage portability; bảy
SKIP symlink backup/doctor, không sửa tests để che hạn chế môi trường. Preliminary
[Product CI50623075857](https://github.com/teamfuturetime/document-inteligence/actions/runs/50623075857)
đúng82db59e/base66d7951 **7/7SUCCESS**: Linux1156PASS, không fail/skip, browser28+9+11+2
PASS và frontend336PASS. Đây là branch PR CI, không final main acceptance. CI đúng
final report HEAD được xác minh/cập nhật trên PR262; không dùng run cũ thay source mới.

Smoke đầu1FAIL vì assertion mới áp nosniff binary lên JSON legacy. Đã đọc contract
export-api.md (JSON giữ no-store, nosniff công bố cho binary) và sửa harness, không
sửa product/expected cũ. Smoke invoice1PASS và application-long1PASS trước commit.
Visibility checker đầuFAIL vì đọc layout marker U+200B của Export Soft Break như
chữ hiển thị; sửa theo logical-run rule đã có trong DOCX readback. Corrected checks
PASS. WSL nested-virtualization/Java/language-registry warnings giữ log; render exit0.
Không đổi expected để che product defect; chưa có production defect có reproduction.

## Commands, packet và bàn giao

Từ root worktree, pinned tools trên PATH/PYTHONUTF8=1, Windows dùng npm.cmd:

```text
python scripts/dev.py frontend-check
uv run --project backend --locked ruff check backend scripts pipeline
uv run --project backend --locked ruff format --check backend scripts pipeline
uv run --project backend --locked pytest backend/tests pipeline/tests -q --basetemp <isolated-external-temp>
uv run --project backend --locked python scripts/generate_contracts.py --check
uv run --project backend --locked python scripts/check_data.py
uv run --project backend --locked python scripts/evaluate_fixtures.py --output runtime/verification/export-140/fixtures.json
uv run --project backend --locked python scripts/check_evaluation_regression.py
uv run --project backend --locked python scripts/check_repository.py
uv run --project backend --locked python scripts/verify_product.py --output runtime/verification/export-140/native-local.json
uv run --project backend --locked python scripts/verify_product.py --auth-mode session --output runtime/verification/export-140/native-session.json
npm --prefix frontend run test:e2e -- --output ../runtime/verification/export-140/preliminary/native
frontend/node_modules/.bin/playwright.cmd test --config frontend/playwright.auth.config.ts --output runtime/verification/export-140/preliminary/auth
frontend/node_modules/.bin/playwright.cmd test --config frontend/playwright.autosave.config.ts --output runtime/verification/export-140/preliminary/autosave
DOCINTEL_ACCEPTANCE_TRACK=google-synthetic-transport playwright test --config frontend/playwright.export-acceptance.config.ts --output runtime/verification/export-140/preliminary/google-synthetic
python runtime/verification/export-140/prepare_visual.py
wsl -d Ubuntu-24.04 --cd <worktree140> bash runtime/verification/export-140/render.sh
python runtime/verification/export-140/check_visual.py
python runtime/verification/export-140/package_packet.py
```

Last Google command dùng env syntax tương ứng shell; actual Windows set env rồi gọi
frontend/node_modules/.bin/playwright.cmd. Runtime logs/exit codes/source/packets ở
`runtime/verification/export-140/`, không commit uploads/DB/traces/runtime artifacts.

Sanitized packet `export-140-preliminary-82db59e.zip`: **6,947,631bytes/136entries**,
SHA256 **`a1caca82ca6dda9a14b66752bbc2654772b6807ae9af59dd6f6634e25b692bff`**.
Gồm27original UI files,27receipt sidecars,12PDFs,63inspection panels, environment/
inventory/visual findings, three runtime reproduce scripts và checksum manifest.
ZIP CRC và toàn bộ hashes trong manifest đã kiểm. Không uploads/DB/cookies/trace
archives/credentials/tools/models; fonts có hashes, không bundle weights.

**Reviewer packet delivery PENDING:** GitHub connector có download artifact nhưng
không upload PR attachment; Product CI hiện hành không upload export runtime artifacts và
brief không cho sửa workflow/settings. Owner có thể lấy ZIP trên workspace140 và
attach trực tiếp vào PR262, hoặc cấp cơ chế artifact được phép. Chưa có URL thực,
không báo reviewer đã nhận/đủ bằng chứng từ local locator. Reviewer vẫn có thể
checkout harness82db59e/chạy lại commands; binary visual packet cần bàn giao riêng.
Report hashes ghi ngoài report trên PR để tránh self-reference.

Sau260 merge: fetch/xác minh ancestry và integratedCI, app checkout sạch trên exact
main SHA, chạy final acceptance với app/harness SHA/diff rõ (config hỗ trợ tách
checkouts), cập nhật matrix/packet. Reviewers **congtri2103/Trí và canhtungdz/Tùng**
tự review; final main/review/delivery gates cònPENDING. Không request Quang.

## Sample identity và original file hashes

| Sample | Document ID | Run ID | Revision | Formats |
| --- | --- | --- | --- | --- |
| application-long | `ca6245f15abe43959a2806093c2ae1af` | `83706e88e7854ae3a3cde9b832934158` | 4 | docx, pptx |
| application-short | `ca6245f15abe43959a2806093c2ae1af` | `83706e88e7854ae3a3cde9b832934158` | 3 | docx, json, png, pptx, xlsx |
| invoice-jpeg | `d2b97735018c4ff3a25f4334456c697d` | `fbc2a5c6dda545bf811a69cb09609167` | 3 | docx, json, png, pptx, xlsx |
| invoice-pdf | `9da0532abe1149ebaa46df26876d5e45` | `03b92fa537f54ad186feb6018e53aea0` | 3 | docx, json, png, pptx, xlsx |
| invoice-png | `2c5a2fd6406f4c3aa3e33d7cbe63aacd` | `001f7dae38a64f8e88920568a5c50323` | 3 | docx, json, png, pptx, xlsx |
| invoice-v2 | `38346648328e47a6b01917ed9c3ca2bc` | `73f5e71cec08427198961c2acea40dd3` | 2 | docx, json, png, pptx, xlsx |

| Original UI file | SHA256 |
| --- | --- |
| application-short.docx | `79a65dd7c86862b03bac4adf918265d3fc0a7f749c50ae70f077257d2abcee01` |
| application-short.json | `1c50a92298369743fc39bfead14eba35b02854a758ca56818cf56372b6cef101` |
| application-short.png | `19abbc23e08129678f0a2d8bad3fae261e4cdc50bda65b3967fe5b5a176c0d3e` |
| application-short.pptx | `5768edc13c0e0e526af26f7ee9dc6afe6eab88191aa12c8add4e2a3153ef997b` |
| application-short.xlsx | `f83044f153b38abe901c942aefe9a07ee6449aa8d1da7f05d7269f0b3abb2f04` |
| application-long.docx | `5eec9fd97755add8ca39848aaf42ee5cef9251fc28f7c711cc8fcc245a8f8391` |
| application-long.pptx | `ea8823aaf8d27d107438e4a8f22d68a8717e821e8cf305d9e41ee0a6e8814b2c` |
| invoice-jpeg.docx | `b0f217c480dfc55851019fc8edc0d00ed56ed0d46a055c9efd863f8bdc667d71` |
| invoice-jpeg.json | `f93f772bbe35bedd6da9cc3a0f610675bb33e59a3242a671f57af4a8b158de9e` |
| invoice-jpeg.png | `fb029b00ccacf3566928864a04b839eaf826a4ec8c840d7fe2fb243c3b3e08c9` |
| invoice-jpeg.pptx | `b11115c12380d952b9ddcc60c54326b41ac6afea950f07e4df6b0f6921b6fb03` |
| invoice-jpeg.xlsx | `ac9eaa5fd66da75ac9b023ac967ade328777b3192412e1495fb054baa71a4f5f` |
| invoice-pdf.docx | `0e377955e097f490a5de42d02a92638e1a315bcd686dd49553c8ec9944edb922` |
| invoice-pdf.json | `3faf7cb8bd8ebd9227876f6bdbe64aab5cb76a00f6fd08b80bfb2aa43a42e652` |
| invoice-pdf.png | `34d1858dfa930be5cf1be26b0eec2767cd47a179aa4b8182f451176dd09eec45` |
| invoice-pdf.pptx | `6ac02b01c4913ed1c7d24f2ba1bfbf5351ddac1b7dd6a41f98bba723e797fe13` |
| invoice-pdf.xlsx | `2972efdcebda87b8860d9dae839553971a45464092cc006881f19906a57132fd` |
| invoice-png.docx | `06ce4628d6bf291e865d42b7115765e13e771a98e93005bbee2671c1ff8a9848` |
| invoice-png.json | `1123fb80c59cd3bfd0104d8ea4030d7fb83e889b1087cb54e525e3170706b263` |
| invoice-png.png | `6ea7343d4d4ebeea4f83503a82de7689959783a621a16d404539ce75c8f803b4` |
| invoice-png.pptx | `ee5d3255c523fdab3d7f7596d7fe4c691d008bb0b54e36a27fdad5b7e8e6a606` |
| invoice-png.xlsx | `beeceb878cf20d610d3d4b39a5f454e088fffc101a0ccb8fae346192f5d90289` |
| invoice-v2.docx | `417d8422e62b146f637e6af6a49c404aa46169225077f12dd7abe49c2eaf4e97` |
| invoice-v2.json | `2daaaabdb453af76bba45fe9927cd0e4444319f23b36deff53eabef4e4aa1bc7` |
| invoice-v2.png | `3eb144838c50793011f82b3a9ca29e1cde5ac250e73d700973ef84f0664ad700` |
| invoice-v2.pptx | `d7e1fda09c2d096a8cbb794988f857224046f1a6a3633c8e0b128d76bc5626b0` |
| invoice-v2.xlsx | `b731db6b79e3f14dab7a4976485ed28742d79dd66d3c88becc899a124f0a51d4` |

## Fresh Office render inventory

| Format/sample | Pages/slides | PDF SHA256 |
| --- | --- | --- |
| pptx/application-long | 58 | `2ea4f3679aea74c4d676e934a8608e7a8b147f4bef2e84ccad1be934755b3b30` |
| pptx/application-short | 2 | `6ae89e2e41b2893206e24ba5853801d29d10225d860179ad17836a832f864b29` |
| pptx/invoice-jpeg | 2 | `98f0015f650d2b8508a45e452c0109998b23350f7a4857e8cf4a0c786f2debc6` |
| pptx/invoice-pdf | 2 | `b6cf55a31b8fe6b78469f3aa9defa1906c8266f02493567c967983c4a6a9972f` |
| pptx/invoice-png | 2 | `7aa47c14a80821cc475d3c8f255431374430a73e5d48ad3c9eef009682881405` |
| pptx/invoice-v2 | 8 | `615d1c9aab57172ceb9621f1d5c5af91ee1b4f9870704dcb9df8cc8e0a876a10` |
| docx/application-long | 18 | `4f63e5a5740066778b65527a74073971f7308b90f0a9761d81ee33555b21d5ef` |
| docx/application-short | 1 | `78e3c1dd515ff7bb297e94668bc05db68d763200c6c09e28e2cb80dd0c613e2c` |
| docx/invoice-jpeg | 1 | `52fa637d6c51031fd848ac10701eb5e4adb7974c0c84535ab5696430c82b15dd` |
| docx/invoice-pdf | 1 | `eace96f0f3303f22871ec8627a4777b0928c4cc1b0f848649d3232b0250607a5` |
| docx/invoice-png | 1 | `401415b615836012a14bd5fdd28076c0ecb836f82272bc5d1396d29f58e4089d` |
| docx/invoice-v2 | 3 | `20c59f1338d3a90fb7869a1e9fae6e16954ed06510e4a66fe33328c849faaf07` |

## Runtime versions in packet

| Tool | Actual version |
| --- | --- |
| python | 3.14.5 |
| node | 24.16.0 |
| npm | 11.13.0 |
| chromium | 156.0.8078.4 |
| playwright | 1.64.1 |
| python-pptx | 1.0.2 |
| python-docx | 1.2.0 |
| openpyxl | 3.1.5 |
| Pillow | 12.3.0 |
| pypdfium2 | 5.15.2 |
