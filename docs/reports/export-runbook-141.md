# EX-13 / #141 — walkthrough và validation

Ngày21/12/2026, Thảo có Codex hỗ trợ. Branch `docs/141-export-runbook`, worktree
riêng `.worktrees/issue-141`, base latest main
`3ddf4cd605c35af8c502aabceb054d26cd2602cc`. Root `minhthao@760ccdcc` có thay đổi
của người dùng được giữ nguyên; không switch/reset/stash hoặc sửa worktree140.
Đọc AGENTS, README, scope/contracts, ADR0013, export specs/API/mappings, issues
#128/#132–#141 và comments/reviews, matrix/report140, Discussion104 đủ body/comments/
replies (7comments; không còn trang). Issue141 body cũ còn ghi Quang/blocked;
[quyền triển khai mới của Owner đã ghi trên issue](https://github.com/teamfuturetime/document-inteligence/issues/141#issuecomment-7902423512),
reviewers hiện hành Trí/Tùng; không request Quang hoặc tự thay acceptance.

Kế hoạch: format/workflow → troubleshooting/limits → evidence/README/index và
walkthrough, một PR target main, Refs #141. Chỉ docs; không production code,
contracts/generated/dependencies/workflow/settings. Không đóng issues/merge hoặc
thay gates84/85. Final acceptance141 **PENDING**, phụ thuộc140 và Owner/reviewer.

## Walkthrough đã thực thi và phần chỉ đối chiếu

Không mở/chạy browser mới trong task141. Không gọi source reading, native API
verifier hoặc mở artifact là browser execution. #140 đã có execution đủ năm format;
production export source c753..base3ddf không đổi, nên không chạy lại toàn bộ
five-format acceptance. [Post-merge report](export-post-merge-140.md) ghi actual
merge/CI/reviews, diff attribution và bảng10issues; [runbook](../product/export-runbook.md)
là hướng dẫn thao tác hiện tại.

| Bước trong runbook | Kiểm trong task141 | Attribution / kết quả |
| --- | --- | --- |
| Upload/OCR → sửa/lưu/xác nhận | Đối chiếu UI source và existing140 native evidence; native `verify_product.py` thực thi mới riêng bên dưới | Không có fresh browser; native verifier là HTTP/TestClient/worker/Tesseract/SQLite, không có UI |
| Nhãn lưu/xác nhận/format/nút tải | Đọc `frontend/src/features/documents/ReviewPanel.tsx`, `ExportControls.tsx`, `exportFormats.ts`, API helper và specs | Đúng `Lưu nháp`, `Xác nhận bản lưu`, `Định dạng xuất`, năm labels/actions; JSON default; change handler không export |
| Dirty/busy/session/stale/no replay | Đối chiếu source guards, controls `Đối chiếu bản mới`, `Giữ chỉnh sửa, dùng revision mới`, `Bỏ chỉnh sửa, tải bản máy chủ` và existing140 matrix | Source/document review; không gây browser outage/session expiry mới |
| 27 file đã tải trong140 | Thực thi mới đọc ZIP c753/0c5e bằng Python3.14.5, kiểm SHA256/CRC/136entries và135manifest-member hashes | PASS; file creation/download là historical140, không phải download141 |
| Nội dung/mục đích format | Mở5JSON,5XLSX,6DOCX,5PNG,6PPTX từ ZIP; JSON so canonical, XLSX sheet inventory, DOCX/PPTX table/text identity, PNG decode/dimensions | PASS limited artifact walkthrough; không thay full field fidelity assertions của140 bằng smoke readback này |
| Metadata | Đối chiếu document/run/revision/schema/confirmed từ inventory từng artifact; JSON exact object, DOCX/PPTX/XLSX có document/run trong metadata | DOCX visibility check bỏ soft wrap U+200B/newlines, không dùng phép bỏ ký tự làm exact-data oracle |
| PNG limit / XLSX cell limit | PNG5ảnh RGB1600wide, H<=10000/pixels<=16M; đối chiếu overflow branch và mappings | Không chạy mới browser overflow; guidance Word/Excel thủ công cho PNG, JSON thủ công cho Excel |
| Visual walkthrough hạn chế | Agent thực sự mở panel cũ `png-application-short-02.png` (footer y1500..1914) và `pptx-01.png` (application-long slides1–2) | Thấy metadata synthetic/model/confirmed, revision4 và leading-zero00390274 trên PPTX, chữ Việt đọc được trong vùng đã xem; không fresh render hoặc xác nhận toàn63panels |
| Human sign-off / delivery | Đối chiếu GitHub discussion/reviews và Actions artifacts | PENDING; PR CI50663436308 và integrated50664405231 đều artifacts=[]; local ZIP không phải reviewer-accessible delivery |

Packet đã đọc từ worktree140, không sửa file gốc:
`runtime/verification/export-140/fresh-c7539ed0/export-140-integrated-main-c7539ed0-0c5e728.zip`.
SHA256 `f1712b4c846ce984ccf8fecade66811d035c0d176553782d6eb9b91be6802ce8`.
Output walkthrough local ignored: `runtime/verification/runbook-141/walkthrough.json`,
giữ27identities/results cùng script tái lập. Full report/hashes và27sidecars nằm trong
packet/report140; không nhận raw DB/uploads/cookies làm docs evidence.

Lượt đầu helper kiểm DOCX identity như text liền bị fail vì soft-wrap U+200B do
layout. Chỉ sửa helper visibility check để bỏ đúng soft wraps, chạy lại packet check
PASS; không sửa original bytes/product/tests/expected. Lần mở ảnh đầu dùng sai tên
panel không tồn tại; đã đọc inventory và mở đúng hai paths nêu trên. Không ghi các
lượt này thành product defect hoặc evidence visual coverage toàn bộ.

## Required validation

Máy task không có `uv` trên PATH (`python -m uv` cũng không có). Dùng interpreter
Python3.14.5 của venv140 đã có, set `PYTHONPATH` tới **backend/src;pipeline/src của
worktree141**, đã xác minh `docintel.config.ROOT` đúng141. Không đổi dependencies/
lockfiles; frontend dùng ignored node_modules junction tới bộ đã có của140.
Node26.13.0/npm11.20.0 khác pins24.16.x/11.13.x, ghi như local compatibility check;
final pinned Product CI phải được kiểm đúng HEAD sau push, không thay bằng local.

Trong bảng, `PY` là interpreter `../issue-140/backend/.venv/Scripts/python.exe`.
Đây là equivalent commands cho required tools khi thiếu uv, không nhận đã chạy
`uv run --locked`. Từ checkout sạch dùng lệnh chuẩn AGENTS/README và lockfiles.
Local logs/output trong `runtime/verification/runbook-141/`, không commit.

| Lệnh thực chạy tại141 | Actual |
| --- | --- |
| `PY -m ruff check backend scripts pipeline` | PASS |
| `PY -m ruff format --check backend scripts pipeline` | PASS211files |
| `PY -m pytest backend/tests pipeline/tests -q` | **FAIL**:1147passed/16failed/7skipped/36errors,403.70s; chi tiết môi trường bên dưới |
| `PY -m pytest backend/tests pipeline/tests --last-failed -q` với `PYTHONUTF8=1` | **FAIL**:48passed/4failed,14.10s; chỉ chạy lại52ca lỗi, không phải full suite PASS |
| `PY scripts/generate_contracts.py --check` | PASS29contracts |
| `PY scripts/check_data.py` | PASS6fixture+150product samples/150parents |
| `PY scripts/evaluate_fixtures.py --output runtime/verification/runbook-141/fixtures.json` | PASS6fixture; không inference/benchmark |
| `PY scripts/check_evaluation_regression.py` | PASS30frozen predictions; không inference mới |
| `PY scripts/check_repository.py` | PASS235Markdown/config/YAML/Action refs; hai local fragment links mới cũng đã đối chiếu |
| `npm.cmd --prefix frontend run contracts:check`, `typecheck`, `lint`, `format:check` | PASS cả4 |
| `npm.cmd --prefix frontend test` | PASS343tests/23files |
| `npm.cmd --prefix frontend run build` | PASS |
| `PY scripts/verify_product.py --output runtime/verification/runbook-141/native-local.json` | PASS20checks, Tesseract thật, auth local |
| `PY scripts/verify_product.py --auth-mode session --output runtime/verification/runbook-141/native-session.json` | PASS26checks; expected notification failure probes giữ log |
| `PY runtime/verification/runbook-141/walkthrough.py` | PASS limited packet/artifact walkthrough như trên |
| Browser five-format acceptance mới | NOT RUN theo source diff; kế thừa appc753/harness0c5e với attribution |
| Microsoft Word/PowerPoint / Google live / independent human visual QA | NOT RUN |

Native mới dùng bundled pipeline config và existing models đọc qua ignored
`runtime/models` junction, không download model hoặc fallback fixture. Verifier
chạy runtime DB tạm, không dùng/ghi vào DB application cũ. Native verifier chỉ
kiểm workflow/JSON hiện có, không phải lượt chạy mới đủ năm formats hoặc benchmark.

Full run ban đầu chưa đặt UTF-8:12failed Android Unicode fixtures và36setup errors
confidence-selector đều do `UnicodeDecodeError` với Windows CP1252. Recheck chỉ52ca
lỗi với `PYTHONUTF8=1` giải quyết48ca này. Bốn FAIL còn lại: ba ca symlink
(`test_android_acceptance` invalid-artifact symlink và hai
`test_storage_portability` symlinks False/True) bị WinError1314; ca
`test_png_wheel::test_installed_wheel_contains_licensed_font_resources` yêu cầu
uv trên PATH, hiện thiếu. Bảy SKIP của full run là symlink privilege probes
backup_publication3/backup_verify2/doctor2. Giữ nguyên full/recheck logs và exit1;
không gộp hai lượt thành full-green hoặc sửa test/dependency/system privilege.
Final pinned CI cần kiểm đủ các ca này; CI Linux là remote evidence riêng.

Links/paths/commands được đối chiếu tồn tại trong repo/source; repository checker
kiểm local links/config/YAML/Actions, không xác minh remote CI. Remote PR/merge/CI
URLs được đối chiếu API trong post-merge report. Không thêm Markdown mirror tests.

## Handoff và giới hạn

Ba mốc Conventional Commits thực chất: guide, troubleshooting, evidence/index/report.
Mỗi mốc đọc staged diff và `git diff --cached --check` trước commit; final HEAD/PR/
CI được ghi trong PR body và handoff, tránh tự tham chiếu HEAD trong commit của nó.
Chờ Trí/Tùng review, final-head Product checks và Owner quyết định. Packet140 chưa
delivery; acceptance140/128/141 PENDING; không tự merge/đóng issues/gỡ gate84/85.
