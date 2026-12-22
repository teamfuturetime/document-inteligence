# Semver range parser advisory — Refs #325

Owner `thao-181`; reviewers dự kiến `congtri2103` và `canhtungdz`.
Đây là follow-up riêng sau #116/#304/#308, không đổi OCR candidate hoặc #85.

## Baseline và provenance

Fresh `main@c55295be2c7f8f42e6e86466853db7b722b630e7`, Windows x64,
Node 24.16.0/npm 11.13.0 đúng pins. Lock SHA-256 trước sửa:
`9a7dfb7826456b61f048f551a0736322796913074722e13777173cf84436a779`.
Registry dùng `registry.npmjs.org`; raw stdout/stderr/UTC/exit receipts giữ trong
ignored `runtime/semver-audit/`, không đưa cache hoặc credentials vào Git.

| Lệnh | Kết quả |
| --- | --- |
| `npm ci --no-fund --no-audit` | exit 0; 22/12/2026 16:57:54–16:58:06 UTC |
| `npm audit --json` | exit 1; đúng 1 moderate: semver 7.8.5, GHSA-rfgr-cjwv-66j6 |
| `npm audit --omit=dev --json` | exit 0; 0 findings trong snapshot này |
| `npm ls semver --all --json` | exit 0; một instance 7.8.5 trong dev tree |
| `npm explain semver --json` | exit 0; parent `@typescript-eslint/typescript-estree@8.71.0` |

`audit` trả JSON hợp lệ và có metadata/advisory cụ thể, nên exit 1 là finding,
không phải network/registry failure. `omit-dev` sạch không phải comprehensive
security audit. Search OPEN/CLOSED issues/PRs theo `semver` và GHSA thấy residual
trong #116/#304/#308, không có remediation cùng scope; PR297/305/310 không vá
semver, PR170 không đổi dependency.

## Kế hoạch đầu ra

Baseline → dependency paths/call-sites → advisory/exposure → compatibility decision
→ atomic npm lock change → clean install/tree → consumer checks → full frontend/build
→ browser/native/cross-platform → residual/rollback → final report/index/handoff.
Chỉ tạo commit khi mỗi mốc có nội dung kiểm được; code/package/lock/tests phụ thuộc
nhau phải đi cùng. Nếu không đủ 11 mốc hợp lý, báo Owner trước bàn giao.

## Dependency paths và call-sites đã cài

`frontend/package.json` pin direct dev dependency `typescript-eslint@8.71.0`.
`npm ls`/`npm explain` cho đúng một `semver@7.8.5`, nhận bởi
`@typescript-eslint/typescript-estree@8.71.0` với parent spec `^7.7.3`.
`@typescript-eslint/parser`, `type-utils`, `utils` và aggregate `typescript-eslint`
đều đi qua cùng `typescript-estree`; không có bản `semver` thứ hai.

Đọc installed `dist/version-check.js`: parser gọi `semver.satisfies()` với
`ts.version` và chuỗi range sinh từ danh sách version cố định `4.7`–`6.0`.
`dist/parseSettings/warnAboutTSVersion.js` gọi `satisfies()` với TypeScript
version và range hỗ trợ cố định `>=4.8.4 <6.1.0`. Search `frontend/src`,
`frontend/scripts`, `frontend/e2e`, Vite và ESLint config không thấy app gọi
semver/range API. Consumer thực tế là ESLint/TypeScript parser trong development,
không phải browser bundle hoặc backend runtime.

## Advisory và exposure

[GHSA-rfgr-cjwv-66j6](https://github.com/npm/node-semver/security/advisories/GHSA-rfgr-cjwv-66j6)
ghi moderate, affected 7.x từ 7.0.0 đến trước 7.8.6, patched 7.8.6.
[Release v7.8.6](https://github.com/npm/node-semver/releases/tag/v7.8.6)
ghi cải thiện hiệu năng range parsing. Vấn đề là CPU denial of service khi parse
range không tin cậy dài chứa nhiều `v`/`=`; API chỉ parse/compare version đơn lẻ
không thuộc mô tả này. Không dựng exploit hoặc PoC.

Installed `typescript-estree` có gọi range API, nhưng input trong hai call-sites
đã kiểm là TypeScript version từ dependency cài sẵn và range cố định trong package.
Không tìm thấy đường nhận range từ upload, review hay browser user. Điều này giảm
exposure trực tiếp của sản phẩm hiện tại, không chứng minh mọi plugin/config tương lai
an toàn. Developer/CI có thể xử lý dependency/config không tin cậy; vẫn vá dev tree.
`npm audit --omit=dev` sạch ở snapshot này không loại trừ các rủi ro tooling hay
ứng dụng khác.

## Compatibility và quyết định remediation

Npm registry metadata của `semver@7.8.6` ghi Node `>=10`, không thêm dependency.
`typescript-estree@8.71.0` yêu cầu `semver ^7.7.3`; Node 24.16.0 pin và
TypeScript 5.9.3 đang cài đáp ứng engines/ranges hiện hành. Semver 7.8.6 giữ API
`satisfies`; upstream mô tả thay bộ chuẩn hóa comparator whitespace bằng scanner,
không đổi exported regular expressions. Không cần parent upgrade hoặc override.

Chọn npm update lock resolution trong parent range, kiểm diff phải chỉ đổi
`node_modules/semver` version/resolved/integrity. Giữ `package.json`, Vite 8.3.7,
parse5 8.1.1, entities 9.0.0, TypeScript/ESLint pins và các source files.
Nếu npm giải thêm dependency khác hoặc API checks lỗi, dừng để đánh giá thay vì
chạy `audit fix --force` hay mở rộng toolchain.

## Atomic lock change và clean install

`npm --prefix frontend update semver --package-lock-only --ignore-scripts
--no-audit --no-fund` exit 0 lúc 22/12/2026 17:02:13 UTC, dùng pinned npm.
Commit `216c99cf` chỉ đổi 3 dòng version/resolved/integrity của
`node_modules/semver`: 7.8.5 → 7.8.6. `package.json`, parent, Vite/parse5 và
mọi package lock entry khác giữ nguyên. Lock SHA-256 sau sửa:
`1645ce0ead27af8eea2d5fb60095c07d05fbe7b48c70cfc814f347c8a5cf83ba`.

Clean `npm ci --no-fund --no-audit` sau patch exit 0 trên pinned Node/npm.
`npm ls semver --all --json` và `npm explain semver --json` exit 0, một instance
7.8.6 dưới `typescript-estree` theo `^7.7.3`. Full `npm ls --all --json` exit 0,
không có `problems` (invalid/extraneous/peer). `npm audit --json` sau sửa exit 0,
0 findings; `npm audit --omit=dev --json` exit 0/0. Đây là registry snapshot,
không cam kết mọi advisory tương lai hoặc security của toàn ứng dụng.

## Focused consumer/tooling compatibility

Với pinned Node 24.16.0 và installed semver 7.8.6, chạy benign check đi qua
`@typescript-eslint/typescript-estree` thật: import `version-check.js` và
`warnAboutTSVersion.js` (đều gọi `semver.satisfies()`), parse TypeScript
`const amount: number = 1;`, kiểm AST `VariableDeclaration`, version gate 5.9
true và 6.0 false. Exit 0; TypeScript thực 5.9.3. Script và stdout giữ trong
ignored runtime, không thêm test chỉ assert package version hoặc dựng payload.
Full ESLint/TypeScript/front-end suites ở gate tiếp theo để kiểm behavior rộng hơn.

## Full frontend và build

Trên checkout sau lock commit `55810737`, pinned Node 24.16.0/npm 11.13.0,
lock hash `1645ce0e…` giữ nguyên trong từng receipt:

| Lệnh hiện có | Kết quả |
| --- | --- |
| `contracts:check` | PASS, exit 0 |
| `typecheck` | PASS, exit 0 |
| `lint` (ESLint + TypeScript parser consumer) | PASS, exit 0 |
| `format:check` | PASS, exit 0 |
| Vitest | PASS 343/343 tests, 23 files, exit 0 |
| `build` | PASS TypeScript + Vite 8.3.7, 62 modules, exit 0 |

Receipts UTC 22/12/2026 17:04–17:05 giữ local. Không sửa test expectations,
timeouts, retries hoặc config để đạt kết quả này. Các gates native/browser và
Windows/Linux CI vẫn được kiểm riêng trước merge.

## Windows native/browser và cross-platform gate

Model helper xác minh cached `vie`/`eng` theo revision khóa
`87416418657359cb625c412a48b6e1d6d41c29bd`; Tesseract thật tại Windows
Program Files. `scripts/verify_product.py` PASS 20 native checks, exit 0.
Browser suites trên pinned Node/npm, uv và Tesseract thực:

| Suite | Result |
| --- | --- |
| Playwright main | PASS 29/29, exit 0 |
| Auth/session | PASS 9/9, exit 0 |
| Autosave | PASS 11/11, exit 0 |
| Google synthetic transport | PASS 4/4, exit 0; không gọi Google live |

Lượt browser đầu dừng trước test vì helper local đặt sai `npm.cmd` trên PATH;
source/test không đổi, sau sửa PATH bốn suites trên đều PASS. Ruff check/format
PASS 267 files; contracts PASS 29, data PASS 6 fixtures/150 samples,
evaluator fixtures PASS 6, repository checker PASS 257 Markdown files.

Full local Python pytest lần đầu exit 1: 1316 passed, 7 skipped, 16 failed,
36 setup errors. Traceback chỉ ra nhiều đọc UTF-8 bằng Windows `cp1252`,
symlink WinError 1314 và wheel test thiếu `uv` trên PATH. Targeted run với
`PYTHONUTF8=1` và temp riêng: 127 passed, 5 failed; ba lỗi do symlink privilege,
một do thiếu `uv`, một vì temp nằm trong Git worktree nên thay đổi tiền đề test.
Rerun với `uv` trên PATH nhưng default Temp gặp permission errors. Không sửa
expected/retries/permissions để làm local suite xanh; Product CI Linux/Windows
trên final HEAD sẽ là gate kiểm full suite độc lập.

## Residual findings, giới hạn và rollback

Full npm audit sau patch không còn finding trong snapshot 22/12/2026; prod audit
cũng 0. Đây là kết quả registry tại thời điểm chạy, không là lời cam kết mọi
dependency an toàn. Advisory chỉ mô tả range parsing từ input không tin cậy;
repo hiện dùng TypeScript version/ranges từ installed tooling, nhưng phải triage
lại nếu đưa range do người dùng hoặc plugin không tin cậy vào parser.

Không thêm allowlist hay suppress audit. Nếu cần rollback vì compatibility mới,
thực hiện reviewed revert atomic lock commit `216c99cf`, chạy lại clean install,
full/prod audit, consumer/frontend/browser gates và công bố semver finding trở lại.
Không tự hạ package rồi tuyên bố đã vá; không đổi OCR/defaults hoặc đóng #85.
Product CI đúng final PR head/base và independent review còn pending ở thời điểm
viết phần này; post-merge integrated CI chỉ có thể xác nhận sau merge thực tế.

## Handoff

Branch `fix/325-semver-advisory` từ `main@c55295be`; issue [#325](https://github.com/teamfuturetime/document-inteligence/issues/325)
theo dõi acceptance. PR riêng target `main`, chỉ lock resolution và tài liệu
evidence/index. Reviewer Trí/Tùng kiểm exact lock delta, consumer range inputs,
full/prod audit receipts, Product CI đúng final head và Windows local limitations.
Không yêu cầu Quang review, tự merge/close issue hoặc tạo release.
