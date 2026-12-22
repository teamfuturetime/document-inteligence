# parse5 advisory trong jsdom tooling — Refs #308

Owner thao-181, Codex hỗ trợ implementation/testing; reviewers congtri2103 và
canhtungdz. [Issue #308](https://github.com/teamfuturetime/document-inteligence/issues/308)
tiếp tục residual từ #116/#304. Không yêu cầu Quang review.

## Baseline audit và provenance

Đã đọc AGENTS, README, CONTRIBUTING, dependency triage #9/#39, scope/contracts,
hướng dẫn cộng tác, #116, #304, [PR305](https://github.com/teamfuturetime/document-inteligence/pull/305)
và [report Vite](vite-304.md). Search open/closed issues/PRs theo parse5/GHSA ID
và kiểm PR305 thực tế chỉ thấy residual; chưa có remediation parse5 riêng.
Sau tạo #308 đã tìm lại: issue #308 và #304, PR305; không có triển khai trùng.
Git/CLI identity thao-181, checkout chính có thay đổi nên giữ nguyên mọi worktree khác.

Khảo sát độc lập tại latest main `60a5f9aee1540c28bd44e0def00bec95dccd051e`.
PR305 chưa merge: task branch `fix/308-parse5-advisory`, worktree `.worktrees/issue-308`
kế thừa đúng base `4033d909459e18d35802ec07323f0d71a12e8a6c` để giữ Vite8.3.7.
PR task sẽ base `fix/304-vite-advisory`; không tính Vite diff hoặc 11 commits #304
thành đóng góp #308. Dependency305, retarget/main CI và post-merge integration còn gates riêng.

Node24.16.0/npm11.13.0 theo pins; registry `https://registry.npmjs.org`, npm configs
user/global rỗng và cache riêng. Dùng binaries có sẵn ở #116 mà không sửa chúng.
Raw stdout/stderr và receipts trong ignored `runtime/parse5-audit/`; receipts ghi
UTC, actual exit, source_start/source_end, dirty status, lock hashes và tool versions.
Không đưa secrets/private runtime artifacts vào Git.

| Snapshot (22/12/2026 UTC) | Full audit | Omit-dev | Clean ci / ls / explain |
|---|---|---|---|
| main60a5f9ae, 06:44:02Z | exit1: parse5 high, semver moderate, Vite critical | 06:44:05Z exit0, 0 findings | ci225packages, ls/explain parse5/jsdom đều exit0 |
| stacked base4033d909, 06:46:25Z | exit1: parse5 high, semver moderate; không Vite | 06:46:26Z exit0, 0 findings | ci225packages exit0; tree sẽ đối chiếu lại sau patch |

Main lock SHA256 `9901059b56d62dd9865f082a5a391aa5eb9939d68a3cfc25c0deaabc5b7b1e12`.
Stacked baseline lock SHA256 `9b3b0a124c3948cc9874976b68e8292dd4c4f51fd71714a604477e98fb518b74`.
Installed trên main: jsdom30.1.2 → parse5 8.0.1, dev tree; ls/explain exit0.
Omit-dev=0 không phải comprehensive security audit hoặc bằng chứng mọi tooling an toàn.

## Plan 11 đầu ra đã lập trước implementation

1. Fresh baseline/provenance trên main và stacked base.
2. Installed dependency paths và parser/serializer call-sites.
3. Official advisory và exposure assessment.
4. API/parent-range compatibility và smallest-remediation decision.
5. Atomic npm-generated package/lock update.
6. Clean install, dependency tree/peers.
7. Normal jsdom parsing/text/entities/events và component compatibility.
8. Full frontend/static/contracts/build.
9. Native/browser/Windows/Linux CI evidence đúng source/base.
10. Residual findings và rollback.
11. Final report/index/handoff, commit inventory và pending gates.

Mỗi mốc có nội dung đã kiểm, Conventional Commits/Refs #308; đọc staged diff và
`git diff --cached --check`. Không thêm test kiểm version, payload advisory,
thay expected/retries/timeouts, sửa workflow/settings hoặc làm semver/OCR/#85.

## Dependency paths và installed call-sites

Stacked installed tree được kiểm lại bằng `npm ls parse5 jsdom vitest vite entities
--all --json`, exit0, receipt `stack-tree` tại `6371aca4`, UTC06:47:29Z:

| Consumer | Parent request / resolved | Vai trò |
|---|---|---|
| frontend devDependencies | jsdom30.1.2 → parse5^8.0.1 / 8.0.1 → entities8.1.0 | DOM environment của component tests |
| Vitest5.0.3 optional peer | jsdom* / deduped30.1.2, không parse5 thứ hai | test runner dùng cùng DOM implementation |
| Vite/plugin-react | Vite8.3.7, giữ từ dependency305 | Không là nguồn parse5 trong installed tree này |

Đọc `node_modules/jsdom/lib/jsdom/browser/parser/html.js`:
`parseIntoDocument` gọi `parse5.parse(markup, config)`;
`parseFragment` gọi `parse5.parseFragment(contextElement, markup, config)`.
Config truyền JSDOMParse5Adapter cho node construction, text insertion, attributes,
template contents và parse options. `living/domparsing/InnerHTML-impl.js` dùng
fragment parser. `living/domparsing/serialization.js` gọi `serialize`/`serializeOuter`
với custom serialization adapter; XML path dùng serializer khác.

Repository `vite.config.ts` đặt environment=jsdom, `test-setup.ts` có jest-dom matchers
và React Testing Library cleanup. ReviewPanel tests thực render/fireEvent/session
và null/conflict behavior. Search src/scripts/config không thấy app import parse5,
jsdom, DOMParser hoặc dangerouslySetInnerHTML. Đây là boundary tại source đã kiểm,
không bảo đảm mọi plugin/input tương lai. Normal DOM probe trước patch exit0 tại
`6371aca4` kiểm document/fragment/entities/form event/serialization, không payload.

## Advisory và exposure assessment

Đã đọc [GHSA-wp8c-jm64-5g84](https://github.com/advisories/GHSA-wp8c-jm64-5g84)
và [official parse5 v8.1.1 notes](https://github.com/inikulin/parse5/releases/tag/v8.1.1)
ngày22/12/2026. Advisory hiện affected>=7.0.0<8.1.1, patched8.1.1, high.
Vì installed8.0.1 nằm trong range nên finding vẫn hiện hành, không phải chỉ snapshot
#304. Release notes mô tả nhiều parser/serializer correctness/security fixes;
không suy tất cả thành exploit trong repository. Không thực thi PoC hoặc input lỗi
được nêu trong advisory/release notes, chỉ dùng normal HTML/Unicode hợp lệ.

| Boundary | Quan sát / implication |
|---|---|
| Test process | Vitest dùng jsdom; parser/fragment/serializer chạy khi xây DOM từ markup trong test tooling. Untrusted test/config có thể ảnh hưởng developer/CI process |
| Dev server | Vite dev scripts bind127.0.0.1; parse5 đi qua jsdom dev tree, không thấy route dev/app nào parse HTML người dùng bằng jsdom |
| Build process | npm ci cài dev dependencies; build chạy tsc/Vite, không khai báo jsdom trong build command; dependency có mặt không chứng minh parser được gọi ở mọi build |
| Browser/runtime | React browser dùng native DOM; Docker final nginx chỉ copy dist, không jsdom server. Không thấy backend upload/review gọi Node parse5; Docker chưa chạy mới ở task này |

Không nhận định production input bị khai thác chỉ từ package severity; cũng không
coi dev-only hoặc omit-dev=0 là lý do bỏ remediation hay comprehensive security audit.
Giữ dữ liệu synthetic, credentials và runtime ngoài Git; không mở public dev server.

## Compatibility và remediation decision

Registry metadata receipts `parse5-meta/jsdom-meta/entities-meta` đều exit0;
đối chiếu installed manifests và jsdom adapters trước khi sửa:

| Thành phần | Evidence | Quyết định |
|---|---|---|
| jsdom30.1.2 | parse5^8.0.1, Node ^22.22.2 hoặc ^24.15.0 hoặc >=26.0.0 | Giữ direct pin và environment; Node24.16.0 đáp ứng |
| parse5 8.1.1 | patched version cùng major8, nằm trong parent range; root export ./dist/index.js như8.0.1 | Dùng upstream release trong range, không override hoặc thêm direct dependency |
| jsdom adapter API | parse, parseFragment(context, markup, options), serialize, serializeOuter với treeAdapter | Kiểm normal DOM smoke trước/sau và existing component suites; parent range không thay runtime evidence |
| entities | parse5 8.0.1 yêu cầu ^8.0.0, candidate8.1.1 yêu cầu ^9.0.0; entities9.0.0 Node>=20.19.0 | Cho npm giải leaf dependency bắt buộc, kiểm exact diff/Unicode/entities behavior |

Entities major9 là transitive dependency do parse5 upstream khai báo, không đổi
jsdom/Vitest/test environment hoặc Node/npm của project. Repo không gọi entities
trực tiếp trong tree đã kiểm. Không có major migration của application/toolchain
cần thực hiện ở đây; nếu normal API/component checks phát hiện incompatibility,
dừng trước đổi parent/test environment và trình Owner trade-off.

Chọn `npm update parse5 --package-lock-only --ignore-scripts --no-audit --no-fund`
với pinned npm11.13.0. Vì parent đã cho phép patched release, package.json không
cần sửa: atomic remediation chỉ chứa npm-generated lock delta, không edit lock
bằng tay hay tạo manifest change giả. Kiểm npm chỉ đổi parse5/entities cần thiết;
giữ Vite8.3.7 từ305, jsdom30.1.2/Vitest5.0.3, semver7.8.5 và pins hiện hành.
Không audit fix --force, blanket override hoặc nâng parent hàng loạt.

## Atomic remediation và clean install

Commit `0c7e638e` chỉ chứa14dòng npm-generated lock delta: parse5 8.0.1→8.1.1,
entities8.1.0→9.0.0, resolved/integrity và declared entities range tương ứng.
Không có node lock cũ nào khác đổi, không package.json/override/test/config change.
Command `lock-update` exit0 tại `ba1b789f`, receipt lưu trước/sau hash thật.

Clean `npm ci --no-audit --no-fund` với lifecycle scripts bật, UTC06:49:26Z,
exit0/225packages tại `0c7e638e49d817c50ce86db6d23421bf4e553e9b`, working tree sạch.
`ls parse5 jsdom vitest vite entities --all --json` và `explain parse5 --json`
đều exit0; một parse5 8.1.1 dưới jsdom30.1.2 trong range^8.0.1, entities9.0.0;
Vitest5.0.3/jsdom/Vite8.3.7 dedupe bình thường, không invalid/extraneous.
Đây là installed tree verification, không chỉ đọc lockfile.

Final dependency lock SHA256:
`9a7dfb7826456b61f048f551a0736322796913074722e13777173cf84436a779`.
Receipts `after-ci/tree/explain` có cùng source_start/source_end và hash trên.
Package.json giữ nguyên hoàn toàn so với stacked base305; Vite patch không bị hạ.

## Focused jsdom và component compatibility

Cùng normal DOM probe chạy bằng pinned Node trước (`6371aca4`, parse5 8.0.1) và
sau (`0c7e638e`, parse5 8.1.1), đều exit0/PASS5nhóm checks:

- JSDOM document parsing giữ Vietnamese text, named/numeric entities.
- DOMParser giữ table structure, leading-zero ID và decimal text.
- Template fragment/custom adapter và serialize roundtrip giữ text/entities/attributes.
- Parsed review form giữ input value và bubbling input event tới form listener.
- Document serialize rồi parse lại giữ text có dấu `<`, `&`, quotes thành text,
  không tự tạo element từ textContent.

Đây là benign compatibility smoke, không advisory payload hoặc security-proof test.
Probe ở ignored runtime, SHA256
`afd316245f1a22c842bfba360bb0cdf9a594fb6209c9c2afe604dc7cc57be5ae`;
receipts `dom-before/dom-after`, sau patch UTC06:49:33Z. Các functions jsdom adapter
thực dùng đã được đi qua, không chỉ assert version của package.

Existing focused Vitest suites ReviewPanel.test.tsx, SessionBoundary.test.tsx,
SourcePreview.test.tsx PASS78/78 trong3files, UTC06:50:00Z tại `0c7e638e`, chỉ report
đang staged; frontend/test/config/dependency bytes ổn định. Các suites render React,
input/events/session và source behavior thật trong jsdom; không đổi expectations,
selection defaults, retries/timeouts hoặc environment. Chưa thấy behavioral gap
của application cần thêm persistent regression; không viết test chỉ lặp lock/version
hoặc tạo exploit để tăng evidence. Full343suite/build vẫn phải chạy tiếp.

## Full frontend/build và repository checks

Source `d3d79eadb0d64e61af3455b71f94f4904b44001b`, clean tracked tree lúc bắt đầu,
Windows x64, Node24.16.0/npm11.13.0, final dependency hash trên:

| Command | Result |
|---|---|
| npm run contracts:check | PASS, exit0 |
| npm run typecheck | PASS, exit0 |
| npm run lint | PASS, exit0 |
| npm run format:check | PASS, exit0 |
| npm test | PASS343/343, 23files, exit0 |
| npm run build | PASS, tsc + Vite8.3.7, 62modules, exit0 |

Frontend receipts UTC06:51:03–06:51:23Z. Component suite dùng jsdom30.1.2 với
parse5 8.1.1 thực, không đổi oracles. Build thành công không phải chứng minh
security hoặc production compatibility toàn diện; app bundle là browser runtime.

Locked Python3.14.5/uv0.12.22: Ruff check và format PASS238files, generated contracts
PASS29, data integrity PASS6fixtures/150samples, check_repository PASS249Markdown.
Evaluator regression PASS30frozen predictions và6fixtures, `new_inference=false`.
Các receipts backend gates đều `source_start=source_end=d3d79ead`, exit0.
Models vie/eng được helper tải/kiểm hash riêng phục vụ required native/browser gates;
không thay OCR candidate, dataset, confidence/config hoặc acceptance #85.

Local full backend/pipeline pytest NOT RUN ở bước này: task chỉ đổi frontend dev
parser resolution; full backend suite/native gates vẫn phải chạy trên final Product CI.
Không mang kết quả local pytest lỗi Windows privilege của #304 thành kết quả mới #308.

## Browser / native và cross-platform gates

Fresh Windows Chromium runs, Node/npm pins và helper-verified vie/eng models:

| Existing command | Result / source_start → source_end |
|---|---|
| npm run test:e2e | PASS29/29, exit0, UTC06:51:43–06:53:53Z, d3d79ead→343bdc8b |
| npm exec -- playwright test --config playwright.auth.config.ts | PASS9/9, exit0, UTC06:51:52–06:53:05Z, d3d79ead→343bdc8b |
| npm exec -- playwright test --config playwright.autosave.config.ts | PASS11/11, exit0, UTC06:53:32–06:54:18Z, 343bdc8b→343bdc8b |
| npm run test:gemini -- --output=../runtime/parse5-audit/gemini-results | PASS4/4, exit0, UTC06:54:06–06:54:27Z, 343bdc8b→343bdc8b |

Native application/invoice PNG/JPEG/PDF và session/two-user chạy backend/SQLite/
Tesseract thật. Application test đối chiếu persisted artifact qua JSON/XLSX/DOCX/
PNG/PPTX download helpers. Các cases HTTP doubles/presentation ghi riêng trong test
titles; autosave dùng dedicated test backend; Google transport synthetic không
phải Google live. Không suy automated file readback là human Office/visual sign-off,
quality benchmark hay final acceptance #85/#140. Retries0, expected/timeouts không đổi.

Docs commit343bdc8b xảy ra trong hai runs đầu; frontend/backend/pipeline/tests bytes
giữ nguyên, lock hash giống trước/sau. Không gọi đó là clean final-HEAD execution.
Raw artifacts/receipts giữ ignored, không publish dữ liệu runtime riêng.

Windows/Linux Product CI phải chạy trên final task HEAD qua workflow_dispatch
`ci.yml` có sẵn vì pull_request trigger chỉ target main/consolidation, không stacked
base. Không sửa workflow hoặc giảm gates. Run URL, actual checkout/head/event và jobs
cuối được cập nhật trên [PR310](https://github.com/teamfuturetime/document-inteligence/pull/310).
Branch dispatch không kiểm synthetic merge-test với main; sau305 merge cần sync,
retarget main và Product CI mới. Post-merge integrated CI vẫn PENDING đến actual merge.

## Đồng bộ sau khi PR305 merge

PR305 đã merge vào `main` tại `8db864c9b3fed3e6d5442a100d7b1a21c1abf3f0`.
Nhánh #308 được merge local với `origin/main` tại
`4d32ddda0b551de6b7f4eaee5481c58af6d0506e`, không có conflict.
Diff so với `main` còn đúng báo cáo này và `frontend/package-lock.json`;
lock giữ Vite 8.3.7, giải parse5 8.1.1 và entities 9.0.0.

Trên checkout tích hợp, `contracts:check`, `typecheck`, `lint`, `format:check`,
Vitest 343/343 trong 23 files và build 62 modules đều PASS. Repository checker
PASS 254 Markdown files. Lượt kiểm này dùng Node 26.13.0/npm 11.20.0 có sẵn
trong phiên, khác pins Node 24.16.0/npm 11.13.0 của dự án; do đó không thay thế
Product CI trên head PR mới. Retarget `main`, CI đúng head và reviewer độc lập
vẫn là gates trước merge PR310.
