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
