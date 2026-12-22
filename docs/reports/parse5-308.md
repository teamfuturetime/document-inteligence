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
