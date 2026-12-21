# EX-12 / #140 — fresh integrated-main export acceptance

PR [#262](https://github.com/teamfuturetime/document-inteligence/pull/262), Refs #140.
Fresh integrated-main execution và agent visual inspection hoàn tất trên main
chứa đủ JSON/XLSX/DOCX/PNG/PPTX. Reviewer/Owner acceptance và evidence delivery
vẫn PENDING; không nhận quyết định thay Trí/Tùng, tự merge hoặc đóng issue.

## Exact source và continuity

- App: **`9dce3c0bd5f7c1234fc82f2b70fe57f79e3ab324`**, detached clean checkout
  `.worktrees/issue-140-main`, `source_dirty=false` trong fresh sidecars/native metadata.
- Harness: **`750b2c65b118dcbdb9e698c5ef1f29559345c98c`**, branch
  `test/140-export-acceptance`, worktree `.worktrees/issue-140`, `harness_dirty=false`
  khi full browser capture. Không uncommitted harness diff trong execution này.
- Giữ branch/worktree/evidence cũ; merge main vào task qua `3d8abad5b24d44da5ce9c73355225c1a15a3b9be`,
  không conflict/reset/rebase/force-push. App riêng giữ sạch trong khi harness ghi report.
- PR260 đã MERGED lúc `2026-12-20T16:33:16Z`; merge commit chính là app SHA trên,
  reviewed head `ea84fc6709a2162bbac5d70155451855e56cbd91` là ancestor.
  Main remote kiểm lại sau execution vẫn `9dce3c0`.
- `git merge-base --is-ancestor` exit0 cho XLSX133 `5f3ff5f1f751bafa136953837e79b72948df3d12`,
  DOCX135 `72139f67f76f0f0c2879edcbf4981b9f18e9ac97`, PNG137
  `6afe18801b4b327632efd4c54a38fcb4cda908f2` và PPTX139 reviewed head.
- Main mới có Android/Paddle asset tooling từ các PR khác. Không cài optional Paddle
  runtime/models hoặc đổi Tesseract/provider/export source. Diff task so main chỉ
  coverage/harness/matrix/reports140; production paths không đổi.

[Preliminary report](export-acceptance-140-2026-12-20.md) là lịch sử app/harness
`82db59e3ab5dfcbbba6f7972afc0b00e86b55465`, production tương đương feature139,
không integrated main. File đó được giữ nguyên SHA256
`9171fc707e857986add25b1f43983521aaa406d5d195bc35beeb42712f6fb5cc`.
ZIP preliminary cũng giữ nguyên `a1caca82ca6dda9a14b66752bbc2654772b6807ae9af59dd6f6634e25b692bff`.
Không dùng file/log/visual preliminary làm kết quả fresh dưới đây. Smoke trước
commit750b ở app9dce/harness3d8 dirty chỉ là thử wiring, không nằm final packet.

## Fresh execution, readback và negative coverage

Lượt mới trên app main: browser regression **28 PASS**, session **9 PASS**, autosave
**11 PASS**, Google synthetic **2 PASS**, exit0 cả bốn. 27 original UI downloads:
JSON5/XLSX5/DOCX6/PNG5/PPTX6; 27 receipt sidecars, hashes/provenance được kiểm lại.
Năm samples đủ năm formats; application-long thêm DOCX/PPTX từ revision4.
Long canonical JSON là HTTP request riêng, không bị đếm thành UI download thứ28.

Native invoice PNG/JPEG/PDF và application: browser upload → Tesseract thật → sửa
→ lưu → xác nhận → tải cả năm formats, backend/SQLite thật. V2 dùng backend/browser/
SQLite thật với **synthetic Google transport**; Google live/native v2 inference
NOT RUN. Data synthetic/sample hợp lệ; scripted review không phải human QA hoặc AI benchmark.

JSON parse/schema bằng ProductExportArtifact từ app checkout, kiểm UI values/identity.
openpyxl kiểm toàn bộ workbook cells/types/order/9metadata. python-docx kiểm đủ
paragraphs/tables/metadata/soft-break fragments; python-pptx kiểm ordered fields/
items/metadata/16:9/continuation/sentinel. Các Python helpers đọc schema/definitions
từ app main, không vô tình import app source của harness branch.
V2 kiểm21headers, tám fields mỗi item, ba persisted rows, duplicate `000DUP`, null,
zero, Unicode, leading zeros và exact decimal `0001.25000000`. Không float conversion,
recompute hoặc fallback từ reviewed null. UI empty → null theo normalization;
empty-string/literal-null/monetary edge cases thuộc renderer tests, không gọi là
native UI empty-string persistence. Mỗi format khớp cùng confirmed document/run/revision.
`exported_at` được phép khác giữa requests và kiểm theo timing chính request đó,
kể cả manual DOCX trước long canonical JSON.

MIME/filename/query/no-store/requestID/binary-nosniff đúng published contracts;
JSON legacy không có assertion nosniff ngoài contract. Mỗi download có đúng một
receipt format/run/revision. Receipt là server generation event, không browser-save
acknowledgement. Sidecar whitelist không chứa cookies/credentials; helper chỉ GET
history, không phát thêm export/retry/fallback.

[Matrix](../testing/export-acceptance-140.md) phân biệt rõ các tracks:

| Scenario | Execution/oracle | Fresh result |
| --- | --- | --- |
| Owner/401/expiry | Auth browser thật + API two-user TestClient | PASS; không foreign attachment/replay |
| Draft/dirty/invalid/busy/row locks | Component matrices + autosave browser + API guards | PASS; không export unsaved/double activation |
| Stale run/revision/concurrent save | API snapshot/concurrency + browser409/native verifier | PASS; rejected409 trước render, accepted detached snapshot giữ revision |
| Renderer/serialization/receipt insert/rollback faults | TestClient monkeypatch/fault injection | PASS; không partial attachment/false success receipt |
| Lost receipt commit ACK | Explicit fault injection | PASS theo contract; receipt có thể persisted dù HTTP500, không exactly-once claim |
| Long text/PNG overflow | Native application confirmed15980W + sentinel, real Pillow/browser | PASS422; không PNG file/receipt/auto fallback, manual Word download readback |
| Disconnect/logout/context change/late response/no replay | Auth browser + HTTP doubles + component cancellation | PASS; tracks có doubles được ghi rõ, không nhận là native network outage |
| Keyboard/mobile/theme/focus/cleanup | Browser regression + components | PASS; scope presentation/interaction, không Office compatibility |

Toàn bộ backend/pipeline suites đã chạy; ba local failures là symlink environment
bên ngoài export scenarios, ghi nguyên ở validation. Không thay expected, giảm checks
hoặc sửa production để che lỗi. Không phát hiện product export defect cần fix trong
fresh acceptance samples. Hai lỗi harness preliminary đã được giải thích ở report
lịch sử, không gọi là defect main hoặc dùng results trước sửa làm bằng chứng sau sửa.

## Fresh visual inspection

Render đúng 12 original Office downloads đã kiểm SHA, không dựng file lại từ JSON.
LibreOffice **24.2.7.2 420(Build:2)**, Ubuntu24.04/WSL2 x86_64, isolated profile/cache,
portable binary138 dùng read-only. Writer `writer_pdf_Export`, Impress
`impress_pdf_Export`, Poppler24.02.0 `pdftoppm -r 96`/`pdftotext -bbox`/`pdffonts`.
Fontconfig resolve bundled **Noto Sans2.008** lấy từ app main:

- Regular `b85c38ecea8a7cfb39c24e395a4007474fa5a4fc864f6ee33309eb4948d232d5`.
- Bold `c976e4b1b99edc88775377fcc21692ca4bfa46b6d6ca6522bfda505b28ff9d6a`.

**Codex agent đã xem fresh63/63 panels** qua view_image:13PNG panels phủ trọn5ảnh,
13DOCX panels chứa25/25pages và37PPTX panels chứa74/74slides. Danh sách actual views
ở `visual/viewed-panels.txt`; findings/counts ở `visual/visual-checks.json`.
Không dùng63 panels preliminary cho lượt này. Chưa thấy clipping/overlap/tofu hoặc
mất readability trong samples. Long DOCX18pages, sentinel page17, metadata page18;
long PPTX58slides, sentinel slide58. V2 DOCX item3 tiếp page3 có repeated header;
PPTX v2 đủ ba items trên slides6/7/8, decimal/zero/null labels/mã trùng rõ.

Pillow decode PNG1600wide/RGB, heights1686 cho ba invoice,1914 application,6580 v2;
13 crops overlap để phủ toàn ảnh gồm items/footer/metadata. Decode không là text
fidelity oracle; không dùng OCR lại làm oracle duy nhất hoặc claim lossless raster text.
PDF line presence/bounds kiểm riêng: PPTX16:9/margin36pt±2; DOCXA4/words trong trang.
NFC/whitespace folding chỉ cho visibility; exact package readback không trim/normalize.
PDF Noto subsets embedded không chứng minh PPTX embedded font; PPTX chỉ typeface.
WSL nested virtualization/javaldx/language registry warnings giữ trong render.log;
render exit0. **Microsoft Office compatibility/Google live/independent human visual QA
NOT RUN; không human sign-off.**

## Validation đúng source

| Gate | Exact source | Actual |
| --- | --- | --- |
| Backend/pipeline full local | App9dce, clean | **FAIL:**1166PASS/3FAIL/7SKIP,410.42s; WinError1314 symlink privilege |
| Ruff / format | App9dce | PASS;203files formatted |
| Contracts / data | App9dce | PASS29;6contract fixtures +150product samples/parents |
| Evaluation / frozen | App9dce | PASS6fixtures;30frozen native predictions, không new inference benchmark |
| Repository | App9dce | PASS222Markdown/config/YAML/Action refs trước thêm report mới |
| Frontend contracts/typecheck/lint/format/tests/build | App9dce | PASS336tests/21files, build exit0 |
| Native verify_product local/session | App9dce/source_dirty=false | PASS20 +26checks; actual Tesseract/models |
| Fresh browsers | App9dce/harness750b, both clean | PASS28+9+11+2;27UI files, all readback PASS |
| Integrated-main Product CI | Push/main9dce, attempt1 | [50650914431](https://github.com/teamfuturetime/document-inteligence/actions/runs/50650914431) **SUCCESS7/7**; Linux1176PASS/no fail-skip, frontend336 |
| Harness Product CI | PR head750b/base9dce, attempt1 | [50652267965](https://github.com/teamfuturetime/document-inteligence/actions/runs/50652267965) SUCCESS7/7; historical sau final docs commit, không thay final HEAD CI |
| Final PR Product CI | Final docs HEAD trên PR262 | Exact HEAD/base/run và kết quả cập nhật trong PR handoff sau commit; không gọi PR synthetic merge là main |

Ba local FAIL: `test_android_acceptance.py::test_invalid_artifact_cannot_support_pass[symlink]`
và hai `test_storage_portability.py::test_symlinks_are_rejected_even_when_target_stays_inside_storage[False/True]`.
Bảy SKIP: backup_publication3, backup_verify2, doctor2 vì runner không cho symlinks.
Không gọi local suite green; Linux integrated-main CI kiểm đủ1176 riêng. Không đổi
system privilege hoặc test expectations. Không lấy CI historical1156 của preliminary
làm số test main mới.

Sau thêm report/matrix, repository check trên task checkout PASS225Markdown/config/
YAML/Action refs. App checkout giữ nguyên sạch9dce; docs thay đổi sau capture không
được ghi nhầm thành uncommitted harness trong capture750b.

## Reproduction và locators

`R=runtime/verification/export-140/integrated-9dce3c0/` trong worktree140;
`G=runtime/verification/export-140-integrated/` trong app checkout140-main.
Logs: R/browser-{native,auth,autosave,google}.log, browser-exit-codes.json,
render.log/render-exit-code.txt; G/{backend-full,frontend,ruff,ruff-format,contracts,
data,evaluation,frozen,repository,native-local,native-session}.log,
check-exit-codes.json/backend-exit-code.txt. Runtime ignored, không commit DB/uploads/
traces/secrets/models/logs. IDs/hashes của originals và PDFs ghi dưới.

App checkout chạy full AGENTS commands với pinned uv0.12.22/Python3.14.5,
Node24.16.0/npm11.13.0; `uv run --project backend --locked`. Full pytest dùng external
Temp basetemp và cache trong G, không sửa collection hoặc skip policy. Frontend dùng
`python scripts/dev.py frontend-check` để chạy đủ sáu gates.

```text
uv run --project backend --locked pytest backend/tests pipeline/tests -q --basetemp <external-temp> -o cache_dir=runtime/verification/export-140-integrated/pytest-cache
uv run --project backend --locked ruff check backend scripts pipeline
uv run --project backend --locked ruff format --check backend scripts pipeline
uv run --project backend --locked python scripts/generate_contracts.py --check
uv run --project backend --locked python scripts/check_data.py
uv run --project backend --locked python scripts/evaluate_fixtures.py
uv run --project backend --locked python scripts/check_evaluation_regression.py
uv run --project backend --locked python scripts/check_repository.py
uv run --project backend --locked python scripts/verify_product.py --output runtime/verification/export-140-integrated/native-local.json
uv run --project backend --locked python scripts/verify_product.py --auth-mode session --output runtime/verification/export-140-integrated/native-session.json
```

Harness checkout set DOCINTEL_ACCEPTANCE_APP_ROOT tới absolute140-main;
DOCINTEL_ACCEPTANCE_TRACK=native-tesseract, chạy từng DOCINTEL_ACCEPTANCE_SUITE
regression/session/autosave với `frontend/node_modules/.bin/playwright.cmd test
--config frontend/playwright.export-acceptance.config.ts --output <R/native|auth|autosave>`.
V2 tách DOCINTEL_ACCEPTANCE_TRACK=google-synthetic-transport, SUITE=native,
output R/google-synthetic. Config compose existing suites; backend/Vite cwd app main.
Sau browser: Python R/prepare_visual.py → WSL Ubuntu-24.04 bash R/render.sh → Python
R/check_visual.py → agent xem mọi panel → ghi actual findings → Python R/package_packet.py.
Scripts/sidecars/inventory trong sanitized packet; package script local trong R.

## Toolchain/models/config

Chromium156.0.8078.4/Playwright1.64.1; python-pptx1.0.2/python-docx1.2.0/
openpyxl3.1.5/Pillow12.3.0/pypdfium2 5.15.2. Native Tesseract5.5.0.20241111,
tessdata_fast revision87416418657359cb625c412a48b6e1d6d41c29bd:

- vie SHA256 `79df64caf7bcfb2a27df5042ecb6121e196eada34da774956995747636d5bfa1`.
- eng SHA256 `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2`.
- Fresh pipeline source SHA256 `f9464a5a6995c03fad8370c33c892274af899eb44c41651216d01607b47dbd5d`;
  khác preliminary do main có asset tooling, không kế thừa hash cũ.
- inference-config-1.1.0:5MiB/16Mpx/timeout30s/PSM6/rotation0/scale1/
  autocontrastfalse/minimum_field_ocr_score0.5; config SHA256
  `3615bd047d1f1e3897482040368f991002d12cfc9bc2e8a9591e871308d1b5ff`.
- label-rules-1.0.0 SHA256 `10e7c040a535cbdbeac240f68a24d0f7149041619d131ec190e6a2d5937eebcd`;
  confidence evidence-minimum-ocr-abstain-1.1.0. Native metadata giữ config/model hashes.

## Packet và gates còn PENDING

Fresh packet `R/export-140-integrated-main-9dce3c0-750b2c6.zip`, **7,018,051bytes,
136entries**, SHA256 **`2a21f2f83c1a98475cc30f6aa21abce817e86f3055c79a368eec7eb0f22f035d`**.
27originals +27sidecars +12rendered PDFs +63inspection panels +environment/inventory/
findings +3reproduction scripts +manifest. CRC và từng member SHA đã kiểm PASS;
chỉ synthetic evidence, không upload/DB/cookie/credentials/trace/model/tool binaries.
Local packet locator không có nghĩa reviewer đã nhận file. **Delivery PENDING**:
workflow Product hiện hành không upload packet; connector không hỗ trợ upload PR
attachment. Owner có thể attach ZIP đã chuẩn bị vào PR hoặc cung cấp cơ chế artifact
được phép. Không sửa workflow/settings, tạo release hoặc dùng dịch vụ mới.

Đọc lại dependency issue bodies/comments:133/137/139 vẫn OPEN, comments cuối là
implementation handoff, chưa có quyết định integrated acceptance riêng.135CLOSED
có acceptance riêng. #140 cung cấp fresh cross-format evidence, không tự đóng các
dependency hoặc xem merge thay acceptance. Trí/congtri2103 và Tùng/canhtungdz cần
review final HEAD; không request Quang hoặc giả nhận approval. Giữ #128/#140OPEN,
gates84/85 nguyên trạng, không tự merge PR262 hoặc bắt đầu141.

## Fresh sample identities

| Sample | Document | Run | Revision | Track |
| --- | --- | --- | --- | --- |
|application-short|`9fe82f2f68a440e6b4a5bbacd032ac9f`|`5f8cb941edb64778b1f07508114cfa89`|3|native-tesseract|
|application-long|`9fe82f2f68a440e6b4a5bbacd032ac9f`|`5f8cb941edb64778b1f07508114cfa89`|4|native-tesseract|
|invoice-jpeg|`86b4bd5983b34a2591cf366d638ce9a3`|`62275b37bca3441c96bb86a26d7260c6`|3|native-tesseract|
|invoice-pdf|`c671f536fc4e474bb350edb4df72e174`|`747b0ca6b22a413aad3fdfd1546fd4e8`|3|native-tesseract|
|invoice-png|`4e604a18be07405f87d389ee045bb203`|`08f46cfacc374c4eaeb2a07b0026d625`|3|native-tesseract|
|invoice-v2|`842044a2906b4bf590a4704972bd6657`|`6ca2d6acf1ff49e4ba3d7678fff34a05`|2|google-synthetic-transport|

## Fresh original UI artifact SHA256

Filename trong từng receipt sidecar là tên tải gốc; alias chỉ phục vụ inspection.

| Sample | Format | Bytes | SHA256 |
| --- | --- | --- | --- |
|application-short|docx|36872|`03e13decb9e0d97f9d9679d24c327cea86466e1ae46dfec3a51fe823bef41aa9`|
|application-short|json|546|`b7345e093d2eebf73ce098313ffa04313d264c4e7738b1d1ef52dad03806e7f8`|
|application-short|png|117639|`19545326326bdae1afdf9233be29462fa01044be43ca26acb180561fa899e56a`|
|application-short|pptx|31205|`924a08fa53bf8015f70b529fe37d775c6ecc1e74bfb21dc33732547181714dff`|
|application-short|xlsx|6123|`dbdb94a8fd73fd84bbbb5a6e02c42a0db7b54f5f7919687024ca5837e15e24f8`|
|application-long|docx|37853|`f1e2faceccbf48ac7465c04c46e7311e885200a6b4f4dfca9c10ab8788435954`|
|application-long|pptx|120672|`a045cbbcfb0f6e54371d54e5c40b3808793cb8e4f447c03eeae6dd9c2e9a0212`|
|invoice-jpeg|docx|36794|`fc618ff57fe1657cda21c6b08d6551516d66355cf57c8e2a2b71146a24a7a35b`|
|invoice-jpeg|json|444|`951df8fde42f707469a9f63d9622a9a7a9e8acbcc5e70a4b3ff363a0502b129a`|
|invoice-jpeg|png|97400|`f194bac8cf3c2aa726b41bc311c8f2dab3bbc451260e92d18b8b11bde781b1c7`|
|invoice-jpeg|pptx|31092|`f4e957ec6d5d5a24129fa14e5c1956cd6e8af43fd45c1515fc31f636b4792150`|
|invoice-jpeg|xlsx|6106|`41f73a6926812c432d7ef96e0ecfe1a10d81785a451e9c1547f84d6cca17e9c3`|
|invoice-pdf|docx|36792|`e1fb1e3a719270b5c4d3a1ef786c6a627b39005f8740319b830d19c658a2c0cf`|
|invoice-pdf|json|444|`627b125919f8df88a77e167fcbabd1ac33722d2ecf0a151b7ff543e2410e4f61`|
|invoice-pdf|png|95680|`a737d637af3506ef09623ab9029390b8d5e88da48b159e97672d234f7beb5751`|
|invoice-pdf|pptx|31091|`fad202d007d61f5c72ecfc4637b194814a6acd5062ff1f1fe62d77d7209ad858`|
|invoice-pdf|xlsx|6106|`03bb6468a1c5fcc70aac68041cc8d95b9af49f184d5732bef1948c8497613ca3`|
|invoice-png|docx|36791|`5d5a636c87e7c0b61735c965aa275a36b15196832c0e0bffbeefcd7b913ecb80`|
|invoice-png|json|444|`cca1cb96676944bc9b55e14220602bc0ea5511a74ca9574c130f6d9925392e8f`|
|invoice-png|png|96723|`92c7147112085bcb6185e571d75e95c5ac52a603cf6c0a2a2f961c0373639a7c`|
|invoice-png|pptx|31090|`56dbd1a93ac12c4b0e2e641bfa126a7fd02ab97678590d8ac9169fef76fe9651`|
|invoice-png|xlsx|6105|`cba2b21595fd26852edd3211e218eafe1f71d544bc05ae9abfd2300efa864a29`|
|invoice-v2|docx|37490|`e116e18789a4832f129027cf744e706f36d6c1b64fb5492ad4e8c93dc51988c9`|
|invoice-v2|json|1262|`7fa577f84ddf416b01bc7073404523b89465e38a71970a8ea1f9fdde75e63cc3`|
|invoice-v2|png|365079|`ae610fb7735a16141db394eb41ed99efe35eb0fc640f52b8a579a4cafb51b2db`|
|invoice-v2|pptx|41697|`58ba6c06ce92a794ae047311efefca4af7d1e58686717977fe8a5db59657fa5a`|
|invoice-v2|xlsx|7976|`d85f17531c7008a9e932aa24f128c4c30cc5138e82c8d3de36bf2fdd6f455efb`|

## Fresh rendered PDF SHA256

| Sample | Format | Pages/slides | SHA256 |
| --- | --- | --- | --- |
|application-long|pptx|58|`35ef2c0f6e2724966995cd782a882bfda947cec6676853413dbae08efcef3b28`|
|application-short|pptx|2|`a1232b4280cb5a10d2223d07eb7151bdc33684e955d2e84204dbfc19525d3990`|
|invoice-jpeg|pptx|2|`f5099c4162f3fdf64146bf5045d9f00f4f44d0ef5eb3dcae3030ed8c7b254946`|
|invoice-pdf|pptx|2|`3c67effaa6dfc50643a3ff4744ccacd48080b03501ba675a22dd9c96c45faefb`|
|invoice-png|pptx|2|`53833f8977333b7dc17fc300d72ad552889a22eb13f90ff566e085479d67bf25`|
|invoice-v2|pptx|8|`56fb7f55c1139c1f9d06141adde57169561511a22f46b40683d05ca89c3fdb98`|
|application-long|docx|18|`fb185e6a121e17df043360671f26f6e48157829cad8af5cd7b64bc496e04e3a7`|
|application-short|docx|1|`c78bbf3a7e264ae22a409e143e712a4b4049196f81e47b1510d1f359b5b0ef6b`|
|invoice-jpeg|docx|1|`a759d8fe36603f0501837823edf51996e5336c0409bb7ce9c93ddefd492e049a`|
|invoice-pdf|docx|1|`c443e016c1c65ab9d9cc1d9caafa790f11a6b9caaebd1b086859f2e18815020f`|
|invoice-png|docx|1|`7736fb306a8abf32528581f17f67bb80c036f240bd40ae0e88faf9b4cbad9abc`|
|invoice-v2|docx|3|`5060cbaaf7f9b429e3f7dc72fc732ac8081ee7dc8a8e21be77f8bc45e67b40a2`|
