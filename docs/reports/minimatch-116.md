# Minimatch advisory remediation — Refs #116

Owner: thao-181, Codex implementation; requested reviewers: congtri2103 and canhtungdz.
Base: `4d7f5839619d2199678962bb5a316ce799b664d3` (fresh origin/main).
Baseline lock SHA256: `8b3c70d1c490d1b9297da0d67af74cbfdfa411196e9ce7dbee3d7e1bafd1530d`.
Worktree: `.worktrees/issue-116`; branch: `chore/116-minimatch-advisory`.

## Execution plan

One issue and one PR; retain the eleven requested meaningful milestones:
dependency inventory; audit provenance; exposure assessment; advisory/compatibility
decision; atomic manifest/generated-lock remediation; clean install verification;
focused tooling behavior; frontend validation; browser/CI evidence; residual and
operational guidance; traceable handoff. Record only actual results. If a milestone
is blocked, document it rather than inventing results or empty commits.

## Baseline inventory

Lock inspection on 2026-12-22 finds two minimatch nodes, both `dev: true`:

| Consumer | Requested minimatch | Resolved |
|---|---|---|
| eslint 10.12.0 | ^10.2.5 | 11.0.8 via existing override |
| @eslint/config-array 0.23.5 | ^10.2.4 | 11.0.8 via existing override |
| @typescript-eslint/typescript-estree 8.71.0 | ^10.2.2 | 11.0.8 via existing override |
| @redocly/openapi-core 1.34.20 | 5.1.9 | nested 5.1.9 |

The override selector is `minimatch@^10.2.2`, not a blanket override of all majors.
GitHub issue #116 has no comments/assignees at preflight. PR search for
`116 minimatch` returned only historical #119 (cross-spawn, already merged).
Read #88/#39/#9 and their comments: previous clean audits are historical snapshots.
No OCR candidate, holdout, export contract, workflow or settings change is in scope.

## Fresh baseline audit receipt

Executed with Node 24.16.0/npm 11.13.0 on Windows x64, registry
`https://registry.npmjs.org`, source `14f19eac88520eb09a3ec405fe57bb251534e40f`.
Full audit UTC `2026-12-21T18:01:01.825310+00:00` exited 1 with three affected
packages: minimatch (low), semver (moderate), vite (critical). Omit-dev at
`2026-12-21T18:01:04.495750+00:00` exited 0 with no findings. These are valid
registry finding exits, not network failures. Neither is exploit validation.

Raw stdout/stderr and command/time/source/lock/version receipts are retained under
ignored `runtime/issue-116/` (`before-full`, `before-prod`, `before-ci`,
`before-tree`, `before-explain`). User/global npm configs are separate empty files;
cache is task-local and inherited NPM_* variables are removed. This is not a
container or full filesystem isolation claim. Initial tool download failed in the
sandbox, then succeeded with approved network access. No credentials were logged.

## Call sites and exposure

Installed dependency source confirms ESLint file enumeration and config-array use
`Minimatch`; typescript-estree uses minimatch in parser/project file selection.
Repository flat config supplies static `dist/**`, `src/lib/api.generated.ts` ignores
and `scripts/*.mjs` selection. No direct minimatch import was found by `git grep`
in frontend source/scripts. Redocly `lib/utils.js` matches a URL against a pattern
using its separate CommonJS minimatch 5.1.9; frontend `scripts/contracts.mjs`
feeds the local generated OpenAPI document to openapi-typescript.

These are build/lint/contract paths. Review/upload/OCR inputs have no demonstrated
path into the affected matcher options in the inspected application code. That is
an exposure assessment, not proof of safety. Untrusted repository changes can still
affect developer/CI tooling. No exploit or advisory payload was executed.

## Advisory and compatibility decision

Checked [GHSA-3924-r96c-gp9w](https://github.com/advisories/GHSA-3924-r96c-gp9w)
and [official release 11.0.10](https://github.com/isaacs/minimatch/releases/tag/v11.0.10)
on 2026-12-22 local: affected >=11.0.6 <=11.0.9; patched 11.0.10; advisory updated
2026-12-04, low severity. Registry metadata confirms 11.0.10 and Node `20 || >=22`,
compatible with repository Node 24.16.0. Nested 5.1.9 is outside this advisory range;
the fresh audit reports no finding for that node. Same package name does not imply
the same affected range.

Choose the exact 11.0.10 patch within the existing scoped override, preserving all
direct pins and the nested Redocly version. Removing the override would restore
major-10 ranges used by all three installed consumers; upgrading upstream tooling
would expand this task unnecessarily. The inherited 10-to-11 override remains a
compatibility risk (see #9 report); this change adds only 11.0.8-to-11.0.10 patch
movement and requires file selection, contract, frontend and browser verification.
No audit fix/force, blanket override or engine pin change is used.

## Clean install and final dependency tree

Dependency commit `4a40398b2b403688b68c66386cb69503ad8eea89` changes only the scoped
override and npm-generated version/resolved/integrity fields for one lock node.
Final lock SHA256: `9901059b56d62dd9865f082a5a391aa5eb9939d68a3cfc25c0deaabc5b7b1e12`.
`npm ci --no-audit --no-fund` passed (225 packages; lifecycle scripts enabled),
then `npm ls minimatch --all` and `npm explain minimatch` both exited 0.
ESLint/config-array/typescript-estree now resolve 11.0.10; Redocly retains 5.1.9.
No invalid/extraneous dependency was reported. Raw receipts: `after-ci`,
`after-tree`, `after-explain` in the ignored evidence directory.

## Focused tooling verification

Before/after `eslint . --format json` from frontend both exited 0. Parsed JSON
results are identical across all 101 selected files, including diagnostics and
ignore selection. `contracts:check` passed against unchanged generated OpenAPI/TS.
The initial baseline `npm exec` attempt used the repository root and could not find
ESLint config (exit 2); corrected cwd to frontend and captured the successful
baseline before updating dependencies. An initial console encoding error printing
the tree did not affect saved npm stdout or its successful exit receipt.
No behavioral test gap requiring a new regression test was identified.

## Frontend validation

Windows x64, pinned Node/npm, dependency bytes from `4a40398b`:

| Command (npm --prefix frontend) | Result |
|---|---|
| run contracts:check | PASS |
| run typecheck | PASS |
| run lint | PASS |
| run format:check | PASS |
| test | PASS, 343 tests / 23 files |
| run build | PASS, 62 transformed modules |

Receipts/stdout/stderr: `contracts`, `typecheck`, `lint`, `format`, `unit`, `build`
under runtime evidence. No production source, expected tests or generated contract
was changed to obtain these results. These local checks do not replace Linux,
native OCR/browser, Windows launcher CI or independent reviewer approval.

## Browser and cross-platform verification gates

Local Chromium `playwright.keyboard.config.ts`: PASS 4/4 at 1280px and 390px,
both focus variants, covering null/recovery/conflict/confirmed export through HTTP
doubles. This is not native OCR or a real Google transport check. Raw receipt:
`browser-keyboard`. Local `uv` is absent; native suites are delegated to the existing
Product CI, without modifying workflows or installing an alternate backend stack.

[PR #297](https://github.com/teamfuturetime/document-inteligence/pull/297) targets
main. congtri2103 and canhtungdz review requests were submitted using authenticated
GitHub CLI after the connector returned 403. No Quang review was requested.
CI must be checked on the final PR head/base, not on an earlier documentation head.
Required jobs: Backend checks, Frontend checks, Windows launcher checks,
Evaluation regression, OCR integration, Browser E2E and the Product checks gate.
Browser CI includes native, session, autosave and synthetic Google suites.
Final-head remote CI and post-merge integrated CI are PENDING at this milestone.

## Residual findings and operational guidance

Final full audit UTC `2026-12-21T18:02:45.569714+00:00`, source `4a40398b`,
exited 1: two affected packages, moderate1/critical1/low0/high0. Final omit-dev
exited 0 with no findings. Minimatch no longer appears in the audit response.

| Residual package | Official advisory | Current / patched line |
|---|---|---|
| semver (dev) | [GHSA-rfgr-cjwv-66j6](https://github.com/advisories/GHSA-rfgr-cjwv-66j6) | 7.8.5 / 7.8.6 |
| vite (dev) | [GHSA-p4f5-76q4-ffq7](https://github.com/advisories/GHSA-p4f5-76q4-ffq7) | 8.3.6 / 8.3.7 |

Primary sources checked on the task date: semver concerns untrusted range parsing;
Vite concerns network-exposed development servers. Repository Vite scripts bind
127.0.0.1. Keep that binding; do not expose the dev server or treat build success as
remediation of the Vite finding. Owner should prioritize separate residual triage;
no package upgrade, issue implementation or exploit for these findings is included
in #116. Audit metadata alone does not establish a product exploit path.

For future reproduction, use repository Node/npm pins, `npm --prefix frontend ci`,
the full/omit-dev audit commands, ls/explain and frontend checks listed above.
Retain stdout, stderr, exit, UTC, source and lock hash in ignored runtime; distinguish
registry/network errors from finding exits. Omit-dev=0 is not a comprehensive
security audit. Recheck all findings at review/integration time.

If a legitimate matching regression is found, revert the atomic dependency commit
through a reviewed follow-up commit/PR and report the reopened exposure; do not
allowlist findings or weaken checks. Remove the inherited major override only when
upstream ranges support an appropriate patched release and repeat compatibility
checks. Owner merge, final integrated CI and issue closure remain separate gates.

## Traceability and handoff

| Milestone commit | Independent output / validation |
|---|---|
| 14f19eac | Baseline lock inventory and eleven-milestone plan; lock metadata inspected |
| 6e81817d | Fresh full/production audit provenance; JSON and exits reviewed |
| f97556d3 | Installed call sites and application boundary; source searches |
| 81aa8f74 | Official advisory/version/engine decision; npm metadata verified |
| 4a40398b | Atomic scoped manifest and npm lock patch; diff checked |
| 32ec44a6 | Clean install and full dependency-tree evidence; npm exits 0 |
| 43219913 | Identical lint JSON for 101 files and contract check |
| 7f40faa8 | Frontend validation; 343 tests and production build |
| 8335a7ed | Browser 4/4 evidence and exact-head cross-platform gates |
| 740d04c0 | Residual advisory inventory and operational/rollback guidance |
| This handoff commit | Complete traceability, preserved scope and review gates |

Each milestone uses Conventional Commits with `Refs #116`; staged diffs and
`git diff --cached --check` were reviewed before committing. Raw logs/tool binaries
remain ignored. Only frontend/package.json, frontend/package-lock.json and this
report are changed. Existing root working-directory changes remain untouched.
No export semantics, OCR candidates/holdout, production code, workflows or settings
were modified. No merge, approval or closure is claimed.

At final local fetch, main remains `4d7f5839619d2199678962bb5a316ce799b664d3`.
Final source HEAD is the tip of this branch (`git rev-parse HEAD`); final lock hash
is recorded above. The PR check suite on that exact tip supplies final CI URLs and
job conclusions; do not substitute the earlier 7f40faa8 run. Review and post-merge
integrated CI are PENDING until completed by their respective owners. After Owner
merge, verify main CI at the actual merge SHA before proposing #116 closure.

## Main synchronization

During CI, origin/main advanced to `0381cec4` (PR #296, Android invoice row search).
Reviewed its nine-file Android-only diff: no dependency/frontend web/AGENTS/workflow
change. Merged main without rewriting history in `8a306812`; task diff remains the
same three files and the lock SHA256 remains unchanged. Prior local checks remain
applicable to identical frontend bytes; remote Product CI must run on the updated
final head against this base. The earlier CI run may be cancelled by concurrency
and must not be cited as final success. This synchronization supersedes the prior
main snapshot above; final CI receipts are attached to PR #297 to avoid changing
HEAD merely to transcribe CI results into this report.

## Required-check follow-up requested by Owner

PR head `f373f0cc` includes main `394096c2` (#275). Product CI run `50867062011`
failed at two different browser steps across attempts: cross-tab recovery logout
did not display login within 20s; a later attempt exhausted the application test's
total 60s budget while waiting for its final PPTX export. Five other product jobs
passed. Prior 7/7 evidence belongs to `001f2fee`, not this newer head.

Owner explicitly requested fixing the failing gate. The scoped follow-up retains
all assertions and zero retries: focus the logout tab, await backend readiness and
active session verification, then assert native POST logout returns 204 and both
tabs show login. The application test now budgets 120s for its full real-OCR and
multi-format export/readback workflow; individual assertion timeouts are unchanged.
No product behavior, expected data, workflow, required gate or dependency changes.
The focus race is an orchestration hypothesis, not a proven production defect.

Windows native reproduction used Node24.16.0/npm11.13.0, uv0.12.22/Python3.14.5,
Tesseract5.5.0.20241111 and helper-verified vie/eng models. Unmodified application
passed in 17.3s locally; unmodified auth recovery passed its first run. An attempted
repeat-each probe reused one backend/user and subsequent runs failed on ambiguous
document buttons, so those repeats do not reproduce the CI logout failure.
Full updated native auth suite passed9/9; updated application passed1/1 in17.2s.
Frontend contracts/typecheck/lint/format,
343 unit tests and build passed; repository checker passed247 Markdown/configs.
Runtime receipts: `reproduce-auth`, `reproduce-application`, `fixed-auth`,
`fixed-application`, `fix-*` under ignored task evidence. Final remote CI evidence
will be recorded on the PR against the new exact head.

Follow-up run `50870073818` on `d549553b` again stalled at long-field PPTX
response despite 120s total budget; this disproves the budget-only hypothesis.
Restored the original 60s application timeout. PPTX helper now fails its response
observation after20s and logs export requests, backend status and UI alerts before
the outer test timeout loses useful context. No retry/expected result was changed.
Diagnostic helper: format/typecheck/lint and native application1/1 PASS locally.
