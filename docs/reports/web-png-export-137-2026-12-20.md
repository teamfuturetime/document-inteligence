# Web PNG export #137 — evidence ngày 20/12/2026

Owner cho phép EX-09 trên `feat/137-export-png-web`, worktree `.worktrees/issue-137`.
Base đã fetch `c815def6a61620d2dafde7dd09303a05cccb8b98`, merge PR249/backend136.
#131 CLOSED; merge136 không đồng nghĩa hoàn tất nghiệm thu136. Integrated
[Product CI50588265143](https://github.com/teamfuturetime/document-inteligence/actions/runs/50588265143)
completed/success trên đúng base. Không port nhánh cá nhân, đổi backend/contracts,
generated files, dependencies, DB hoặc renderer. Không triển khai138/PPTX.

Implementation `6b5e7cb`; browser coverage `94ef41ad16ebd4bac51a47fc062d409232116786`.
Các lượt native/browser dưới đây chạy trước commit các file tương ứng, trên cùng
nội dung được commit không thay đổi. Final HEAD/base và Product CI riêng được
ghi trên PR; không dùng integrated CI của base để xác nhận source mới.

## Hành vi và coverage

PNG dùng chung authenticated request → complete Blob → canonical filename →
anchor cleanup/object URL revoke. Không có frontend renderer hoặc pipeline mới.
JSON vẫn mặc định; chọn format không request. Guidance PNG overflow dùng format
của request, hướng dẫn chọn Word/Excel thủ công và bỏ thông điệp giới hạn ô Excel
nếu envelope dùng chung code. Excel/Word giữ guidance hiện hành.

API/helper matrix mở rộng PNG: persisted route/run/revision, arbitrary raw bytes,
filename, HTTP401/403/404/409/422/500 diagnostics/no download/no replay; abort,
logout, đổi user, session verification, reconnect và yêu cầu mới phải explicit.
Component matrix: JSON default/options, manual retry, request ID mới thay lỗi cũ,
PNG/XLSX overflow phân biệt, draft/dirty/old run/no review/processing/invalid/offline,
invoice v2 invalid/dirty rows và edit/add/delete/restore locks, double activation,
focus retained/moved và context teardown bỏ bytes cũ. Shared low-level tests giữ
URL revoke; API matrix cũng xác nhận anchor cleanup và exact bytes PNG.

Expected reject-format test đổi `png` thành `PNG` vì lowercase PNG nay được hỗ trợ;
uppercase vẫn bị từ chối. Không sửa expected để che defect.

## Lệnh và kết quả thực chạy

Runtime Windows, Python3.14.5, uv0.12.22, Node24.16.0/npm11.13.0,
Playwright1.64.1 (pinned Chromium156.0.8078.4), Pillow12.3.0/FreeType2.14.3, SQLite3.53.1,
Tesseract5.5.0.20241111. Font Noto Sans/hash giữ nguyên từ backend136.

| Lệnh | Kết quả |
| --- | --- |
| `python scripts/dev.py frontend-check` | PASS contracts/typecheck/lint/format, 302 tests/21 files, production build |
| `npm --prefix frontend run test:e2e -- invoice.spec.ts application.spec.ts png-export.spec.ts keyboard-review.spec.ts` | PASS 11/11; bốn native workflows, bảy HTTP-double interaction cases |
| `npm --prefix frontend run test:gemini` | PASS 2/2; Google transport synthetic, backend/SQLite/render/download thật |
| `uv run --project backend --locked ruff check backend scripts pipeline` | PASS |
| `uv run --project backend --locked ruff format --check backend scripts pipeline` | PASS 188 files |
| `python scripts/generate_contracts.py --check` | PASS 29 contracts |
| `python scripts/check_data.py` | PASS 6 fixtures +150 product samples |
| `python scripts/check_repository.py` | PASS 209 Markdown files/config/YAML/Action refs |
| `python scripts/evaluate_fixtures.py --output runtime/verification/png-web-137/fixture.json` | PASS 6 evaluator fixtures, không phải benchmark |
| `python scripts/check_evaluation_regression.py` | PASS frozen30; không chạy inference mới |
| `python scripts/verify_product.py --output runtime/verification/png-web-137/native-local.json` | PASS native20, Tesseract thật |
| `python scripts/verify_product.py --auth-mode session --output runtime/verification/png-web-137/native-session.json` | PASS native26, session/ownership thật |
| `uv run --project backend --locked pytest backend/tests pipeline/tests -q --basetemp runtime/verification/png-web-137/pytest-isolated` | 1053 PASS, 4 FAIL, 7 SKIP, 36 ERROR; không green |
| `PYTHONUTF8=1 uv run --project backend --locked pytest backend/tests/test_confidence_selection.py backend/tests/test_android_acceptance.py::test_nonrepository_is_blocked -q --basetemp <fresh-external-temp>` | PASS 37/37 sau sửa test environment, không đổi source/expected |

Lệnh Python dùng `backend/.venv/Scripts/python.exe` hoặc `uv run --project backend
--locked python` với locked environment. Full backend local không green. Ba FAIL
còn lại và bảy SKIP là quyền symlink Windows (WinError1314); không đổi tests để
né quyền này. Required Linux Product CI phải kiểm full1100 trên final HEAD/base.

Các lượt chưa đạt ban đầu: Prettier được gọi nhầm cwd không tìm thấy paths;
format check quét custom browser output; full frontend phát hiện test cũ coi PNG
chưa hỗ trợ và hai selector strings bị PowerShell stdin encoding làm hỏng trong
test mới. Đã sửa paths/output location/test expectation theo feature và Unicode
test literals, rồi full frontend302 PASS. Source production không bị lỗi encoding.
Full backend với Temp mặc định:356 PASS/744 ERROR, WinError5 trên `pytest-of-Admin`;
probe `-x` xác nhận setup lỗi, lượt bị ảnh hưởng không được coi là green.
Lượt Temp riêng trong checkout hoàn tất:1053 PASS/4 FAIL/7 SKIP/36 ERROR.36 ERROR
là fixture confidence đọc Unicode bằng default cp1252; một FAIL là ca cố ý kiểm
nonrepository nhưng Temp lại nằm trong checkout. Chạy lại đúng37 ca này với
`PYTHONUTF8=1` và fresh Temp ngoài checkout:37 PASS. Ba symlink FAIL/bảy SKIP vẫn
còn; không cộng các lượt để giả full suite green. CI Linux là validation riêng.

## Browser tải file thật

[Helper](../../frontend/e2e/png-download.ts) kiểm HTTP200, image/png, no-store,
nosniff/request ID, document/run/revision query, filename, PNG signature, Pillow
decode RGB/width1600/height<=10000/pixels<=16M, receipt format png và focus.
JSON snapshot được lưu riêng để đối chiếu mapping; JSON và PNG có exported_at
khác nhau vì hai requests. Các files/runtime DB/logs/images/panels nằm ngoài Git.

| Sample | Document ID | Run ID | Revision | Dimensions |
| --- | --- | --- | --- | --- |
| invoice PNG input | `4324c0e5bc3a493fac2fffb204512046` | `8d35d112abf64f60bad2573abbb0ec85` | 3 | 1600×1686 |
| invoice JPEG input | `6fa2c771184e4d7196160f2a8707308a` | `79bba71ad65d4a52891300c569dea6c2` | 3 | 1600×1686 |
| invoice PDF input | `7ad3aad596f343c3ba6ada3ef135f332` | `03bbb864677c4ccda5a2a885b7ad28a1` | 3 | 1600×1686 |
| application | `4aef63d4f6314ab8acaff282f2edd69e` | `3475b7337d7448b19b6f061beee126ec` | 3 | 1600×1914 |
| invoice v2, three items | `a7d89c28cc9b481e90069c6bd45f6418` | `1d37e79d54c243219e7fa904f769c2a1` | 2 | 1600×6580 |

| Sample | Download SHA256 |
| --- | --- |
| invoice PNG input | `6c23f425b495603f6f693e1daf78d03e46fb36acb1da9542f7f6be24377c612d` |
| invoice JPEG input | `af5281341ecfd189e6ef41ef4dc9df6674c04657c7587d17da225f028da66783` |
| invoice PDF input | `12868a3968832d5324ee7d993c5d282acadc4da4bc62ab5ae30f7f4571f2f6f6` |
| application | `f2c50e9fd9f9b8238cd907346808efa3413a7b700d6a917a5bbff31f3b062670` |
| invoice v2 | `bc01d27cedbf4ff7bdcbf4f338d5351f93d5bf41f86461160761fa76ab3674f4` |

Bốn v1/application workflows dùng native Tesseract thật và scripted review từ
synthetic samples hợp lệ. Invoice v2 dùng synthetic Google transport hiện hành;
không có Google live, không tuyên bố native Google hoặc OCR accuracy benchmark.
JSON/XLSX/DOCX cũng tải/readback qua suites này, không chỉ PNG.

## Overflow và kiểm trực quan

Application tiếp tục sửa request_content thành16000 ký tự W, lưu và confirm thật.
PNG trả422 EXPORT_TOO_LARGE từ backend/Pillow budget; browser giữ selection PNG,
focus alert, đúng request ID/guidance Word/Excel, không download hoặc request mới
trong1100ms. History không có PNG receipt tại revision overflow. Chọn DOCX không
request; tự bấm mới tải Word thành công. Đây là real persisted overflow, không
HTTP double. Hai responsive keyboard cases còn kiểm500/manual retry và delayed
success với HTTP doubles; session verification case bỏ response cũ và không replay.

Agent đã xem toàn bộ năm PNG qua13 overlapping panels, gồm đủ21 header/ba item
blocks/tám trường mỗi item của v2 và cuối metadata của mọi sample. Quan sát IDs
0 đầu, quantity `0001.25000000`, hai mã `000DUP`, Vietnamese/XML-like text,
zero/null và9 metadata phù hợp persisted snapshot/mapping. Chưa thấy clipping,
overlap hoặc thiếu item ở các sample đã xem. Ranh giới panel có thể cắt chữ;
panel kế tiếp chồng100px. Đây không phải OCR readback chứng minh chữ lossless.
Hai controls screenshots1280px/light và390px/dark đã được xem: nhãn rõ, focus
hiển thị, guidance xuống dòng và không overflow ngang. Không thay human QA/review.

## Giới hạn và bàn giao

Native full workflow/session verification riêng theo `verify_product.py` PASS20/26;
required final CI có gates riêng. Google live NOT RUN.
Native backend136 evidence được liên kết, không nhận là lượt render mới của137.
Chờ final Product CI trên final PR HEAD/base và review thực của **congtri2103** và
**canhtungdz** theo chỉ đạo Owner mới, thay reviewer cũ cho137. Không tự xác nhận
scope/review thay họ, không yêu cầu Quang review137, không merge/đóng137/bắt đầu138.
