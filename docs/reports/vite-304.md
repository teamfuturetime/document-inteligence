# Vite advisory remediation — Refs #304

Owner: thao-181, Codex hỗ trợ implementation/testing. Reviewers theo chỉ đạo
hiện tại: congtri2103 và canhtungdz; không request Quang.
[Issue #304](https://github.com/teamfuturetime/document-inteligence/issues/304)
tiếp tục finding Vite từ [#116](https://github.com/teamfuturetime/document-inteligence/issues/116)
và [PR #297](https://github.com/teamfuturetime/document-inteligence/pull/297).

## Baseline và kế hoạch

Base `60a5f9aee1540c28bd44e0def00bec95dccd051e`, latest main sau fetch.
Branch `fix/304-vite-advisory`, worktree `.worktrees/issue-304`.
Giữ nguyên mọi checkout/thay đổi khác, #298 và PR301/302/303.
Git identity local và CLI đã xác minh thao-181. Connector ghi issue trả403;
CLI tạo issue bằng quyền hiện có, không đổi tài khoản/settings.

Đã đọc AGENTS, README, CONTRIBUTING, scope/contracts, dependency triage #9/#39,
[báo cáo #116](minimatch-116.md), issue #116 và PR297 thực tế đã merge.
Search open/closed Vite và GHSA-p4f5-76q4-ffq7 không có remediation trùng;
PR297 giữ Vite8.3.6 và chỉ xử lý minimatch. Search semver/parse5 advisory IDs
không có task trùng tại thời điểm kiểm. Không mở rộng scope sang hai findings đó.

Mười một đầu ra đã lập trước implementation: baseline; exposure inventory;
advisory/compatibility decision; atomic manifest+lock; clean install; tooling
verification/regression nếu có gap thật; dev/HMR/build/preview; browser/native;
cross-platform CI; residual findings; final handoff. Không tạo test hoặc commit rỗng.
Mỗi mốc dùng Conventional Commits/Refs #304, đọc staged diff và staged whitespace check.

Fresh receipts trong ignored `runtime/vite-audit/`, không đưa raw environment,
secrets hay runtime evidence riêng vào Git. Node24.16.0/npm11.13.0 đúng pins,
dùng binaries đã có ở worktree #116 mà không sửa chúng; user/global npm config
rỗng riêng, cache riêng, registry `https://registry.npmjs.org`.

| Baseline command | UTC start | Exit / kết quả |
|---|---|---|
| audit --json | 2026-12-22T05:50:51.529473Z | 1, valid finding response: Vite critical, semver moderate, parse5 high |
| audit --omit=dev --json | 2026-12-22T05:50:54.855362Z | 0, không finding; không phải comprehensive security audit |
| ci --no-audit --no-fund | 2026-12-22T05:51:13.971795Z | 0, 225 packages |
| ls vite @vitejs/plugin-react vitest rolldown --all --json | 2026-12-22T05:51:22.448190Z | 0 |
| explain vite --json | 2026-12-22T05:51:23.073006Z | 0 |

Source SHA của tất cả baseline receipts là base trên. Lock SHA256:
`9901059b56d62dd9865f082a5a391aa5eb9939d68a3cfc25c0deaabc5b7b1e12`.
Vite8.3.6 installed, direct dev, dedupe qua plugin-react6.1.2,
Vitest5.0.3 và @vitest/mocker5.0.3; Rolldown1.2.16.

## Exposure inventory

Đọc installed manifests, package scripts, vite.config, Playwright configs,
Dockerfile/nginx và frontend source tại base:

| Boundary | Quan sát / giới hạn kết luận |
|---|---|
| Installed affected version | Vite8.3.6 nằm trong affected >=8.3.0 <8.3.7; dependency dev trực tiếp và peer dùng chung |
| Dev startup | `dev` script bind127.0.0.1; vite.config đặt port5173/strictPort, proxy API tới loopback mặc định; không khai báo host public |
| Browser suites | Playwright khởi Vite bằng --host127.0.0.1; temporary backend/SQLite, không dùng runtime người dùng |
| Preview | Script `vite preview --host127.0.0.1`; không tự suy preview có cùng exposure từ advisory chỉ mô tả dev server |
| Production artifact | Docker build chạy Vite, final image nginx chỉ copy dist; không chạy Vite dev server. Chưa chạy Docker trong task này |
| App input | Upload/review gọi backend API; không thấy app runtime import Vite server. Tests import Vitest và pdfThumbnail có vite/client type reference |

Advisory chỉ ra điều kiện dev server mở ra network. Loopback làm giảm exposure
trong cấu hình được kiểm, không biến affected package thành patched và không bảo đảm
mọi CLI override, port forwarding/proxy hoặc môi trường tương lai an toàn.
Không dựng exploit, PoC, payload hay kiểm truy xuất file ngoài ứng dụng.
Không có bằng chứng từ inventory này để khẳng định production RCE hoặc toàn bộ
production build/runtime an toàn. Omit-dev audit chỉ kiểm tập dependencies đó.

## Advisory và compatibility decision

Nguồn chính thức đã đọc ngày22/12/2026:
[GHSA-p4f5-76q4-ffq7](https://github.com/advisories/GHSA-p4f5-76q4-ffq7),
[Vite8.3.7 release notes](https://github.com/vitejs/vite/releases/tag/v8.3.7).
Advisory ghi patched8.3.7 cho dòng8.3 và fix liên quan Rolldown; release notes
ghi cập nhật Rolldown1.2.18. Không thực thi PoC được đăng trong advisory.
Registry metadata command `view vite@8.3.7 version engines dependencies peerDependencies
--json` exit0, receipt `compatibility`, UTC05:51:52Z tại base.

| Compatibility | Installed / candidate requirements | Quyết định |
|---|---|---|
| Node | Vite8.3.6 và8.3.7 đều ^20.19.0 hoặc >=22.12.0 | Node24.16.0 pin đáp ứng, không đổi runtime |
| plugin-react6.1.2 | peer Vite ^8.0.0, Node ^20.19.0 hoặc >=22.12.0 | Giữ pin |
| Vitest5.0.3 | peer Vite ^6.4.0 hoặc ^7.0.0 hoặc ^8.0.0; Node ^22.12.0 hoặc ^24.0.0 hoặc >=26.0.0 | Giữ pin, chạy existing suites |
| @vitest/mocker5.0.3 | optional peer Vite ^6.0.0 hoặc ^7.0.0 hoặc ^8.0.0 | Dedupe Vite patched, kiểm lại npm ls |
| Rolldown | Baseline1.2.16; Vite8.3.7 yêu cầu ~1.2.18 | Cho npm giải dependency bắt buộc và platform binaries; kiểm exact lock diff |

Chọn exact Vite8.3.7, patched patch nhỏ nhất trong dòng đang dùng; không theo gợi ý
audit nâng8.4.5 khi không cần. Không major migration, blanket override, audit fix,
workflow/config/public-host hoặc production source change. Full/omit-dev audit sau
phải xác nhận finding Vite hết; semver và parse5 ghi riêng, không nâng âm thầm.
Nếu phát hiện regression chức năng, revert atomic package+lock bằng reviewed PR,
ghi exposure được mở lại; không giảm assertions/timeouts hoặc thêm retries.

## Atomic remediation và clean install

Commit `a86c4a94` chỉ đổi frontend/package.json và npm-generated package-lock.
Lệnh pinned npm: `install --save-dev --save-exact vite@8.3.7 --package-lock-only
--ignore-scripts --no-audit --no-fund`, exit0; không sửa lock bằng tay.
Npm giải Rolldown1.2.19 trong range bắt buộc ~1.2.18; platform bindings đồng bộ1.2.19.
Lock bổ sung optional WASI binding và dependencies @emnapi/core/runtime2.0.0-beta.2,
@emnapi/wasi-threads2.2.0, @napi-rs/wasm-runtime1.2.6, @tybys/wasm-util0.10.5,
tslib2.9.1 theo package upstream. Đây là transitive optional graph, không direct
prerelease pin hoặc architecture/toolchain migration. Windows x64 dùng native binding.
Không có node lock cũ nào khác đổi version; semver/parse5, React, plugin-react,
Vitest và runtime pins giữ nguyên. Linux/Windows native bindings cần CI kiểm riêng.

Sau commit, clean `npm ci --no-audit --no-fund` (lifecycle scripts bật) exit0,
225 packages, UTC05:54:29Z. `ls vite @vitejs/plugin-react vitest rolldown --all
--json` và `explain vite --json` đều exit0; một Vite8.3.7 dedupe cho tất cả consumers,
Rolldown1.2.19, không invalid/extraneous. Receipts `after-ci/tree/explain` tại
source `a86c4a9410a84bf7b3247ffa7d68d9f4378416c0`.
Lock sau SHA256 `9b3b0a124c3948cc9874976b68e8292dd4c4f51fd71714a604477e98fb518b74`.

## Tooling regression verification

Tại `47bd25f3`, Windows x64, cùng dependency bytes của atomic commit:
`npm --prefix frontend run contracts:check`, `typecheck`, `lint`, `format:check`
đều exit0; `npm --prefix frontend test` exit0, 23 files/343 tests PASS.
Receipts `contracts/typecheck/lint/format/unit`, UTC05:55:00–05:55:27Z.
Vitest5.0.3 thực sự chạy với Vite8.3.7; không đổi test selection, excludes,
assertions, timeouts hay retries. Existing suites kiểm review/null, downloads,
export/session errors và UI; không thay thế native browser/Google evidence.
Không tìm thấy behavior gap cần thêm unit test chỉ để kiểm version hoặc lặp
manifest; dùng suites hiện hành và functional startup/HMR tiếp theo.

## Dev / HMR / build / preview

Production build tại `47bd25f3` exit0: Vite8.3.7, 62 transformed modules,
TypeScript build cùng lệnh `npm --prefix frontend run build`. Không đổi app source.
Chromium smoke tại `b93fe69c`, UTC05:56:34Z, PASS:

- Load root qua configured Vite dev server HTTP200, xác minh actual binding127.0.0.1.
- Module probe riêng cập nhật `before` → `after` qua HMR; document marker còn nguyên,
  chứng minh không full reload. Probe files chưa tồn tại trước chạy và được dọn finally.
- Preview dist HTTP200, root được mount, actual binding127.0.0.1.

Receipt `dev-smoke.json`; dùng createServer/preview API với vite.config hiện hành,
ports15204/15205 riêng, đóng servers/browser sau chạy. Đây là tooling smoke, không
end-to-end product acceptance: backend8000 không chạy nên dev proxy session/readiness
báo ECONNREFUSED dự kiến, không tính đó là API PASS. Native/browser suites riêng
khởi backend tạm sẽ kiểm workflow và script `npm run dev` thật.

## Browser và native validation

Source `b5656349b0648233962a7af3fc2ab9f4cd813e7f`, Windows x64,
Node24.16.0/npm11.13.0, Python3.14.5/uv0.12.22,
Tesseract5.5.0.20241111, model revision87416418657359cb625c412a48b6e1d6d41c29bd.
Helper tải/kiểm SHA256 vie/eng riêng; không dùng runtime/DB của người dùng.
Các commands dưới là existing suites, mọi exit0, không retry hoặc giảm oracle.

| Command | Kết quả / attribution |
|---|---|
| scripts/verify_product.py | PASS20checks, native local, UTC05:58:10Z |
| scripts/verify_product.py --auth-mode session --output runtime/verification/session-native.json | PASS26checks, native session, UTC05:58:15Z |
| npm run test:e2e | PASS29/29, UTC05:57:57–06:00:23Z; native invoice PNG/JPEG/PDF và application; presentation/HTTP-double cases được ghi rõ trong test titles |
| npm exec -- playwright test --config playwright.auth.config.ts | PASS9/9, UTC05:59:00–06:00:23Z; actual session/two-user/native workflows |
| npm run test:gemini -- --output=../runtime/vite-audit/gemini-results | PASS4/4, UTC06:00:44Z; backend/SQLite thật, Google transport synthetic, không live Google |
| npm exec -- playwright test --config playwright.autosave.config.ts | PASS11/11, UTC06:01:22Z; dedicated test backend, HTTP CAS/concurrency/recovery; không inference benchmark |

Application native test tải JSON/XLSX/DOCX/PNG/PPTX và dùng các helpers
checkXlsxDownload/checkDocxDownload/checkPngDownload/checkPptxDownload đối chiếu
persisted artifact. Files/roundtrip/hash receipts ở ignored frontend/test-results;
không nhận automated checks này là human Office visual sign-off hay final #140/#85 acceptance.
Native session stderr có `notification_delivery_failed` trong negative check được
suite chấp nhận; không thay response/test để che lỗi. NO_COLOR/FORCE_COLOR warnings
của Playwright không làm commands fail. Receipts browser-*/native-* giữ stdout,
stderr, source và exit thật. Không chạy Google live hoặc Paddle experiment mới.

## Residual findings và vận hành

Đưa inventory này trước mốc cross-platform CI vì CI còn chạy; không đổi scope
hoặc giảm số đầu ra thực. Fresh audit sau tại `b5656349`:
receipt `after-full` bắt đầu **05:58:40.710254Z** ngày22/12/2026,
exit1, valid audit response; `after-prod`05:58:41.946075Z exit0.
Full affected packages3→2: critical1→0, high1 và moderate1 còn nguyên.
Vite không còn trong vulnerabilities map. Không gọi full audit sạch.

| Residual (dev) | Path / installed | Advisory / patched | Trạng thái |
|---|---|---|---|
| semver moderate | typescript-eslint8.71.0 → typescript-estree8.71.0 → semver7.8.5 | [GHSA-rfgr-cjwv-66j6](https://github.com/advisories/GHSA-rfgr-cjwv-66j6), 7.8.6 | Không sửa trong #304 |
| parse5 high | jsdom30.1.2 → parse5 8.0.1 | [GHSA-wp8c-jm64-5g84](https://github.com/advisories/GHSA-wp8c-jm64-5g84), 8.1.1 | Finding mới so với #116, không sửa trong #304 |

Đã đọc hai advisories chính thức, chỉ đánh giá version/config, không tạo payload.
`npm ls semver parse5 --all --json` exit0, receipt `residual-tree`UTC06:00:21Z.
Các versions này không thay đổi trong lock patch. Search open/closed advisory IDs
chưa có follow-up riêng tại preflight; chưa tạo hoặc bắt đầu task remediation khác.
Owner cần quyết định follow-up riêng cho hai findings. Không biến dev dependency
thành miễn trừ; không suy app upload exposed từ severity package đơn lẻ.

Giữ dev/preview loopback, không thêm public-host overrides hoặc đưa secrets vào
toolchain chạy source/config không tin cậy. Khi tái kiểm, dùng pins và clean lock,
lưu UTC/source/hash/exits; registry metadata thay đổi dù lock giữ nguyên.
Rollback phải qua reviewed revert atomic package+lock `a86c4a94`, rồi chạy lại
validation và công bố Vite finding trở lại; không allowlist hoặc hạ gates.

## Cross-platform CI và local gate attribution

[PR #305](https://github.com/teamfuturetime/document-inteligence/pull/305),
[Product CI50985966734](https://github.com/teamfuturetime/document-inteligence/actions/runs/50985966734):
completed/success7/7 tại **intermediate HEAD b5656349**, base60a5f9ae.
Checkout logs và GitHub commit metadata xác nhận merge-test
`f548f1d61d860e25e026ad05cb594f227b2c4e8a` có ordered parents
base60a5f9aee1540c28bd44e0def00bec95dccd051e + headb5656349b0648233962a7af3fc2ab9f4cd813e7f.

Backend checks (Linux1293/1293), Frontend checks, Windows launcher checks,
Evaluation regression, OCR integration, Browser E2E và Product checks đều SUCCESS.
Windows job thực chạy setup/frontend và launcher/backup/process/readiness/PDF checks;
Linux browser job chạy main/session/autosave/Google synthetic suites. CI evidence
không thay local logs hoặc independent review/acceptance. Không gọi intermediate
run này là final HEAD CI; sau handoff commit phải kiểm run mới trên final HEAD/base.

Local Ruff check/format PASS238files. `scripts/dev.py backend-check` ban đầu
FAIL tại pytest setup:446passed/847errors, WinError5 truy cập shared
`C:\Users\Admin\AppData\Local\Temp\pytest-of-Admin`. Không thay tests hoặc
chạy lại Ruff. Đang chạy riêng pytest với fresh basetemp do tempfile tạo ngoài Git;
kết quả lần đầu được giữ trong receipt `backend-check`, không ghi đè.

Các gates chưa đến được do pytest fail đã chạy riêng tại `f89f818e`:
generate_contracts --check PASS29, check_data PASS6fixtures/150samples,
check_repository PASS248Markdown/configs. Evaluator regression tại `b93fe69c`
PASS30frozen predictions và6fixtures; không new inference. Final handoff cần
ghi kết quả isolated pytest, final diff/checker và final CI riêng.

## Final handoff và commit inventory

| Mốc | Commit | Đầu ra |
|---|---|---|
| 1 | 868472f0 | Fresh audit baseline, source/hash/exits, kế hoạch |
| 2 | 8bd43de8 | Dev/build/runtime exposure inventory |
| 3 | 7d3f466a | Official advisory và compatible patch decision |
| 4 | a86c4a94 | Atomic Vite manifest + npm-generated lock |
| 5 | 47bd25f3 | Clean install và dependency paths/peers |
| 6 | b93fe69c | Tooling checks và 343 unit tests |
| 7 | b5656349 | Dev startup/HMR/build/preview |
| 8 | 28d39687 | Browser/native/export results, attribution |
| 9 | f89f818e | Residual semver/parse5 và operational/rollback guidance |
| 10 | 09aee195 | Intermediate cross-platform CI và local failure evidence |
| 11 | Commit chứa mục này | Final docs/handoff, operations index và validation summary |

Mọi commit Conventional Commits, `Refs #304`, staged diff và
`git diff --cached --check` được đọc/kiểm. Final SHA không tự nhúng vào chính
commit: lấy bằng `git rev-parse HEAD` và đối chiếu PR305 head/base/run metadata.
PR body lưu exact final HEAD/base, inventory và final CI run URL sau push.
Không lặp native/browser chỉ để gán evidence lên docs-only commits: dependency,
app source, suites và workflow bytes giữ nguyên từ execution b5656349.

Source scope cuối: frontend package/lock, report này và link cập nhật trong
[tooling security operations](../operations/frontend-tooling-security.md).
Không sửa app code/version, tests, pins, workflow/settings, public dev server,
backend/pipeline/Android/contracts/dataset. Không sửa/đóng PR301/302/303.

Pending trước tích hợp: independent review của congtri2103/canhtungdz và Owner
quyết định merge; sau merge cần CI đúng actual main merge SHA trước closure.
Không tự merge/đóng #304/#116, tạo release hoặc bắt đầu task khác. Residual
semver/parse5 cần Owner ưu tiên follow-up riêng. Docker, Google live và Paddle
experiment mới NOT RUN; không thuộc bằng chứng đã PASS ở task Vite này.

Final docs working tree: check_repository PASS 248 Markdown/configs,
relative links PASS, không thêm anchors; `git diff --check` PASS và lock hash
giữ nguyên. Isolated pytest đang chạy lúc chuẩn bị handoff commit; kết quả cuối
và final Product CI được cập nhật trên PR305 để tránh commit chỉ sao chép CI
liên tục. Không coi trạng thái PENDING này là PASS hoặc bỏ lần lỗi Temp trước.
