# EX-12 / #140 — đồng bộ Library và fresh main c7539ed0

PR [#262](https://github.com/teamfuturetime/document-inteligence/pull/262), Refs #140.
Report này ghi execution mới sau main tích hợp web Library #261 và Android #254.
Reviewer/Owner acceptance và packet delivery tách riêng khỏi technical checks.

## Source và sửa conflict

- App exact integrated main **`c7539ed02163925fe171324e690d06c606273321`**, detached
  `.worktrees/issue-140-main-c7539ed0`, source_dirty=false khi capture/native verifier.
- Harness **`0c5e728351ac54fdf6db75aa6374ad9856f6c229`**, source_dirty=false khi full
  browser capture; branch/worktree140 hiện có, không tạo lại hoặc ghi đè dirty changes.
- Local8c589c0 được fast-forward tới remote4a36d9b5 đã merge main1a3bb38, giữ lịch sử
  của người khác. Merge mainc753 qua0c5e728, chỉ hai content conflicts tại import của
  application.spec.ts/invoice.spec.ts. Giữ `recordExportEvidence` từ140 và
  `openLibrary, openWorkspace` từ main; không bỏ assertions hoặc đổi expected.
- Diff riêng so main vẫn coverage/harness/config/matrix/reports140. Android/web UI/
  backend/pipeline upstream được kế thừa, không nhận là implementation140; không
  sửa production renderer/API/schema/dependencies/workflows/settings. Không reset,
  rebase, amend, force-push hoặc merge PR vào main.
- [Preliminary report82db](export-acceptance-140-2026-12-20.md) và
  [integrated report9dce](export-acceptance-140-integrated-9dce3c0.md) giữ nguyên.
  Chúng là evidence đúng các app/harness SHA đã ghi, không kết quả của mainc753.
- Sau capture, remote task có merge main Android-only #273 thành
  `a6d3db2a8b9739653d66c393cd27b194f12fb101`, base main
  `b60414bb40faed9ee5796d3bffb3e87c64cd7643`. Đã fast-forward giữ cập nhật này;
  diff c753..b604 chỉ21files Android, frontend/backend/pipeline/scripts/contracts
  không đổi. Không đổi nhãn app execution thành b604 hoặc harness capture thành a6.

## Fresh functional acceptance

App/backend/Vite/schema/definitions dùng checkout mainc753, tests từ harness0c5e.
Browser upload → OCR → sửa → lưu → confirm → JSON/XLSX/DOCX/PNG/PPTX. Invoice
PNG/JPEG/PDF và application dùng Tesseract native thật; invoice v2 dùng backend/
SQLite/browser thật với explicit synthetic Google transport, không Google live/native
v2 inference. Samples synthetic được phép; scripted UI review không human QA.

27 UI originals:5JSON/5XLSX/6DOCX/5PNG/6PPTX,27matching receipts. Năm samples đủ năm
formats, application-long thêm manual DOCX/PPTX cùng revision4. Long canonical JSON
là request API riêng, không được đếm thành UI download thứ28. JSON/schema/from-app,
openpyxl cells/types/order/9metadata, python-docx tables/paragraphs/soft-break fragments,
python-pptx sections/tables/continuation/16:9/fullmetadata đều dùng existing assertions.
Mọi field/item/provenance khớp persisted confirmed document/run/revision; không float
conversion/recompute/fallback/truncate. V2 đủ21headers/3items/tám fields mỗi item,
duplicate000DUP, persisted order, null/zero/leading zeros/exact0001.25000000/Unicode.
UI empty→null theo normalization; literal-null/empty-string/monetary edge cases thuộc
renderer suites, không gọi là native UI empty-string persistence.

Export timestamps được phép khác giữa requests; timing so chính request đó, kể cả
manual DOCX trước long canonical JSON. MIME/filename/query/no-store/requestID đúng
contract; binary-nosniff riêng, không ép JSON legacy thêm header ngoài contract.
Receipt là server generation event, không browser-save acknowledgement; helper chỉ
GET history, không gửi lại export. Sidecar whitelist không cookie/credentials.

Negative owner/401/draft/dirty/invalid/stale run-revision/concurrent save được kiểm
qua auth/autosave/native verifier/API/component matrices. Renderer/serializer/receipt
insert/rollback/lost-ACK dùng explicit TestClient fault injection. HTTP doubles kiểm
late bytes/session/context/disconnect/no replay; không gọi tất cả là native outages.
Lost ACK có thể để receipt persisted dù HTTP500, không exactly-once claim. Real Pillow
PNG overflow422 với long confirmed revision không file/receipt/auto fallback; manual
Word readback giữ15980W+sentinel. Không thay expected hoặc giảm checks để che lỗi.

## Fresh visual và environment

Render đúng hashes12Office originals, không dựng lại từ JSON. LibreOffice24.2.7.2
420(Build:2), Ubuntu24.04/WSL2 x86_64, portable tool138 read-only, isolated profile/cache.
Writer writer_pdf_Export/Impress impress_pdf_Export, Poppler24.02.0/pdftoppm96DPI/
pdftotext-bbox/pdffonts; Fontconfig resolve bundled NotoSans2.008 từ appc753:

- Regular SHA256 `b85c38ecea8a7cfb39c24e395a4007474fa5a4fc864f6ee33309eb4948d232d5`.
- Bold SHA256 `c976e4b1b99edc88775377fcc21692ca4bfa46b6d6ca6522bfda505b28ff9d6a`.

Codex agent viewed63/63 fresh panels:13PNG panels covering5whole images,13DOCX panels covering25/25pages,37PPTX panels covering74/74slides. No clipping/overlap/tofu observed within these samples. Long DOCX18pages: sentinel17/metadata18; long PPTX58slides: sentinel58. Invoice v2 item3 continues onto DOCX page3 with repeated header; its three PPTX items stay on slides6/7/8. Actual view receipts: R/visual/viewed-panels.txt; findings: visual-checks.json. PNG heights1686 (3invoices),1914(application),6580(v2).

PNG Pillow decode RGB1600wide/budget/integrity; decode không là text oracle. Toàn ảnh
được xem qua overlapping crops, không OCR lại làm oracle duy nhất. PDF word bounds/
line presence kiểm riêng; whitespace/NFC folding chỉ cho visibility, không exact
package fidelity. PDF subset embedding không chứng minh PPTX embedded fonts.
WSL/javaldx/language-registry warnings giữ trong render.log; không coi là failures
nếu render exit0. Microsoft Office compatibility/Google live/independent human QA
NOT RUN; agent inspection không human sign-off.

## Validation và defect/setup log

| Gate | Source | Actual |
| --- | --- | --- |
| Full backend/pipeline local | Appc753 clean | **FAIL:**1189PASS/3FAIL/7SKIP,400.43s; WinError1314 symlink privilege |
| Frontend full checks/build | Harness0c5e, frontend production bằng mainc753 | PASS343tests/23files, build exit0 |
| Ruff / format | Appc753 | PASS209files |
| Contracts/data/evaluation/frozen | Appc753 | PASS29contracts,6fixtures+150product samples/parents,6evaluator fixtures,30frozen predictions |
| Repository | Appc753 | PASS224Markdown/config/YAML/Action refs; task docs check ghi trong PR handoff |
| Native verify_product | Appc753 clean | PASS20local +26session, recheck reports/exit0 |
| Fresh browser suites | Appc753/harness0c5e both clean | PASS29regression +9auth +11autosave +4Google synthetic, all exits0 |
| Main Product CI | Push/mainc753, attempt1 | [50659259764](https://github.com/teamfuturetime/document-inteligence/actions/runs/50659259764) SUCCESS7/7;1199LinuxPASS/no fail-skip; browser29+9+11+4 |
| Merge harness CI | PR head0c5e/basec753 | [50660622748](https://github.com/teamfuturetime/document-inteligence/actions/runs/50660622748) SUCCESS7/7; historical sau docs commit |
| Final PR CI | Docs HEAD/base mới nhất | Exact HEAD/base/run và actual status cập nhật trong PR handoff sau commit; không lấy CI0c làm final HEAD CI |

Ba local FAIL giữ nguyên: test_android_acceptance invalid artifact [symlink] và
hai test_storage_portability symlinks [False/True]. Bảy SKIP: backup_publication3,
backup_verify2, doctor2 vì runner không cho file symlinks. Không gọi local full suite
green, không đổi quyền hệ thống/expected hoặc gọi Linux CI là local execution.
Không phát hiện product export defect trong fresh acceptance samples.

Lượt setup đầu ở `runtime/verification/export-140/sync-c7539ed0` khởi động browser/
native verifier trước khi dependency/model preparation hoàn tất: native readiness
assert FAIL, application timeout; browser lượt đó đã dừng. Đây là lỗi thứ tự orchestration,
không phải product defect hoặc evidence PASS. Log được giữ, không trộn với fresh run.
Sau xác minh models sẵn sàng và clean app/harness, full browser chạy lại ở root fresh
riêng; native verifier `native-local-recheck`/`native-session-recheck` chạy lại từ đầu.
Không thay source/expected hoặc reuse partial captures để chứng minh fresh PASS.

## Commands và evidence locators

`R=runtime/verification/export-140/fresh-c7539ed0/` trong task140;
`G=runtime/verification/export-140-sync/` trong app140-main-c7539ed0.
App/harness venv/Node dùng locked dependencies: Python3.14.5/uv0.12.22,
Node24.16.0/npm11.13.0, Chromium156.0.8078.4/Playwright1.64.1. python-pptx1.0.2,
python-docx1.2.0/openpyxl3.1.5/Pillow12.3.0/pypdfium2 5.15.2. Models/config/source
hashes được lấy fresh từ native verifier và `visual/environment.json`, không kế thừa
pipeline hash9dce khi main đã thêm Paddle tooling. Không cài optional Paddle runtime.

Task frontend: pinned `python scripts/dev.py frontend-check` chạy đủ contracts,
typecheck/lint/format/tests/build. App full backend dùng `uv run --project backend
--locked pytest backend/tests pipeline/tests -q --basetemp <external-temp> -o
cache_dir=runtime/verification/export-140-sync/pytest-cache`. Static gates chạy Ruff
check/format backend/scripts/pipeline, generate_contracts.py --check, check_data.py,
evaluate_fixtures.py, check_evaluation_regression.py và check_repository.py.
Native `scripts/verify_product.py --output G/native-local-recheck.json` và
`--auth-mode session --output G/native-session-recheck.json`, qua locked uv.

Browser set DOCINTEL_ACCEPTANCE_APP_ROOT tới absolute140-main-c7539ed0,
DOCINTEL_ACCEPTANCE_TRACK=native-tesseract và lần lượt SUITE=regression/session/autosave;
`frontend/node_modules/.bin/playwright.cmd test --config
frontend/playwright.export-acceptance.config.ts --output R/native|auth|autosave`.
Google tách TRACK=google-synthetic-transport/SUITE=native/outputR/google-synthetic.
Logs R/browser-{native,auth,autosave,google}.log và browser-exit-codes.json;
task frontend log ở sync-c7539ed0/frontend.log. App gates/native/fullbackend logs ởG.
Reproduce visual: Python R/prepare_visual.py → WSL Ubuntu-24.04 bash R/render.sh →
Python R/check_visual.py → agent xem tất cả panels → actual findings → package_packet.py.

## Packet và handoff

Fresh ZIP `R/export-140-integrated-main-c7539ed0-0c5e728.zip`:6,866,035bytes/136entries, SHA256 `f1712b4c846ce984ccf8fecade66811d035c0d176553782d6eb9b91be6802ce8`. CRC/all member SHA256 PASS. Original27 +receipt sidecars27 +PDF12 +inspection panels63 +environment/inventory/findings +3reproduction scripts +manifest. Previous packets82db/9dce remain unchanged.

Reviewer delivery vẫn PENDING: local ZIP không chứng minh reviewer đã nhận packet;
Product workflow không upload export packet, connector không có PR attachment upload.
Owner attach sanitized ZIP vào PR hoặc cung cấp artifact mechanism được phép; không
tự thay workflows/settings/tạo release/upload dịch vụ mới. DB/uploads/secrets/cookies/
traces/model weights/runtime không commit. #133/#137/#139 acceptance riêng và
Owner/Trí/Tùng approval không được thay bằng merge hoặc CI xanh. Request congtri2103/
canhtungdz review final HEAD; không request Quang hoặc tự approve PR của mình.
Giữ #128/#140 cùng dependency issues mở theo chỉ đạo, gates84/85 không đổi, không141.


## Fresh native model/config provenance

```json
{
  "engine_version": "5.5.0.20241111",
  "model_revision": "87416418657359cb625c412a48b6e1d6d41c29bd",
  "model_sha256": {
    "vie": "79df64caf7bcfb2a27df5042ecb6121e196eada34da774956995747636d5bfa1",
    "eng": "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2"
  },
  "pipeline_source_sha256": "f62c944fce9e4f509dd8697da1dc61b492d82e5768cd0b6c1154a731050b5bce",
  "config": {
    "version": "inference-config-1.1.0",
    "max_upload_bytes": 5242880,
    "max_image_pixels": 16000000,
    "timeout_seconds": 30.0,
    "psm": 6,
    "rotation": 0,
    "scale": 1.0,
    "autocontrast": false,
    "minimum_field_ocr_score": 0.5
  },
  "config_sha256": "3615bd047d1f1e3897482040368f991002d12cfc9bc2e8a9591e871308d1b5ff",
  "rules_version": "label-rules-1.0.0",
  "rules_sha256": "10e7c040a535cbdbeac240f68a24d0f7149041619d131ec190e6a2d5937eebcd",
  "confidence_version": "evidence-minimum-ocr-abstain-1.1.0"
}
```

## Fresh sample identities

| Sample | Document | Run | Revision | Track |
| --- | --- | --- | --- | --- |
|application-short|`2c19128c768f4e6686a8d973645d7617`|`249dbe1145e44dc89c8fff11873f1f2f`|3|native-tesseract|
|application-long|`2c19128c768f4e6686a8d973645d7617`|`249dbe1145e44dc89c8fff11873f1f2f`|4|native-tesseract|
|invoice-jpeg|`59468f98f27a40fd9ebefd0979542b12`|`8755ce832b3542b6a1a4174314825223`|3|native-tesseract|
|invoice-pdf|`b4a0b4a29daa4fe8b9859d7e6ab0a7d5`|`f45909c227ba47cb8c0dce5f8902107d`|3|native-tesseract|
|invoice-png|`4f8ec0bec55b473fb01f91d05c5b191c`|`564db5b6b26148f0816a235fb3163cc7`|3|native-tesseract|
|invoice-v2|`f97120745de548c49965d23028d4c3a5`|`fbb1db295f6f440ead07992569d97358`|2|google-synthetic-transport|

## Fresh original UI artifacts

| Sample | Format | Bytes | SHA256 |
| --- | --- | --- | --- |
|application-short|docx|36874|`9871160db3f89bff35063fa2a0cfcbdcb5ebd30f875db9dc0c9652c80a4d3f89`|
|application-short|json|546|`9c794648c66c81f74dcff635c6e7293841cb3cd413115f509fb85347801a6dc1`|
|application-short|png|116697|`1fc9d9222eb9d3b08a75c5652f0373d510c680de6d43729ff02ae27d1c4a79e7`|
|application-short|pptx|31206|`9fce5e31245afcc85dc0f0aed0358b0c970e373383b4f8368fc51e96cf86e2c0`|
|application-short|xlsx|6123|`dd948f899e9fb942c5f75d795f45e02a47482478aa62f38dddd5da675b8dfe8c`|
|application-long|docx|37853|`89383e9ed26c78a920c48b86018b576f065f474fe010adb5a6c78960127c2aab`|
|application-long|pptx|120666|`611f784426445b01076e3dc33331fe36051306135eaf08bd66631d2bf3cbf514`|
|invoice-jpeg|docx|36791|`81fc8554b1970a2a194257f3905e5de3ee92797eca8a3ecd71c0baaa71c77369`|
|invoice-jpeg|json|444|`731aa3d25615a68894231b0193cbf07b17851c4393fbc07f423d7897a385d4bd`|
|invoice-jpeg|png|96200|`420610592e3b88399d565a6605652a8f84341a069eff3b9195615f136f3bbb33`|
|invoice-jpeg|pptx|31094|`7c14af9c27bd5b767ae3cca7cb825623bd156e4a910cec86901851d827c22302`|
|invoice-jpeg|xlsx|6106|`c1dfb7c78446bd37759a950dccba242fbc96ca9fd79dafd58894f2f5b16a6154`|
|invoice-pdf|docx|36793|`8d8d2c8b8a66b8e3a86f36987fd226f98c099208738c97f6f4be81ddb3b452b3`|
|invoice-pdf|json|444|`ece54ca88afb7f5f89bd21beb686c252cf10ec38bd936853b6c33c827d540921`|
|invoice-pdf|png|96130|`651d3f171ff2090868dd5b518d6febd35d22eabb066b5f6a8bfb40a50791b501`|
|invoice-pdf|pptx|31091|`c4196c02f0547d5a164120512e12bd3786eb6d77e09ecfb9da9cf068339bec73`|
|invoice-pdf|xlsx|6104|`5212f1af3d75597bd3859d85bf7525fd5f406fa4f6528fe33fbfe346cf8b8f65`|
|invoice-png|docx|36792|`82a5f91fe54e75143496c462a90d374e6050ca4fab14aa8e716d764cfc7e8bab`|
|invoice-png|json|444|`597bc6704d91c17997891d27f0e2cca1a007d91374bfcccf9ddcf9267ab8f198`|
|invoice-png|png|96618|`3072c664c0d4ae3c27d3744bf35cd2bbf5be0fc84dfd9c4ee53ed7e56c8eeba7`|
|invoice-png|pptx|31091|`9042ba426a7ae22f6d8d37699206469c5d9db75a7505ff86229788161ee391c8`|
|invoice-png|xlsx|6109|`f8729853eab7b0020c4f4ce00d8d53fb0f55db3f7e5e69f5fecc77244c651e32`|
|invoice-v2|docx|37489|`b57720c0ff8518f21db6d8fc5b53ceaa61965cd76af09d83d370db080dbee0f4`|
|invoice-v2|json|1262|`a161e159aef8f3a0d9ddac1b3114e3cee87dbf698372f54c480c2cff8d74ca2c`|
|invoice-v2|png|364933|`50c7909c786cb34c4b93fdd82d66552d24b2a85220da6c02d09fc20907696efa`|
|invoice-v2|pptx|41699|`7c3409983fe280c3ed3025477a280b50e05d0c18fc655ee571254743b352313d`|
|invoice-v2|xlsx|7977|`f03327fa1e432c73dadb0bd59eabd854e2aad965df885340bb7d60a800adb669`|

## Fresh rendered PDFs

| Sample | Format | Pages/slides | SHA256 |
| --- | --- | --- | --- |
|application-long|pptx|58|`6f3de0f9043fa4ed4c526a5824d506b8049f4dc1a1c7e92a1355cba380193919`|
|application-short|pptx|2|`0bc3483a324e6bf13b0e21096a252f7a6de4a934368223f1db024d4474a56dd6`|
|invoice-jpeg|pptx|2|`573bd70f34f8ca604ff5367f4e643fcc3cee1d2bcf813cc6536314d4cae5a714`|
|invoice-pdf|pptx|2|`8ac9e130b905c2aab4d12753cc24ffbfb2cca8ee012d20db275bf3ca63889d39`|
|invoice-png|pptx|2|`9857ff3b558fa5be41b82fbbdee060a5f580b30e829d54d4d7fd895d9e5c3407`|
|invoice-v2|pptx|8|`9c650fac3802860626c666219ec79abd8336a897cb98e9b284ad2ef49792a3ca`|
|application-long|docx|18|`d3100497b0d4b622381d4414563310b48a1e38b4f5ecfe21ca8d31cfcb75852c`|
|application-short|docx|1|`e5d4ab80252e2dc3b5f64730979c4ada9881f4e09cd4b6bbe13bfcf78f61a234`|
|invoice-jpeg|docx|1|`c765a65f354998ba3d3280ceba9e9e5caa905d05fbf81664f52f54e6a16eb89c`|
|invoice-pdf|docx|1|`35f83431a0dd75e7c75e146af55546921aad745d3840e5f878ce42d9b6bad1ee`|
|invoice-png|docx|1|`e07020d9c6b1fb9b514a4016fc238802310915bb28e6fe76dd353a6432c63daf`|
|invoice-v2|docx|3|`c3c62089557657691f2ca0cb7385165e2766b4759094890786ef55a4df5bce92`|
