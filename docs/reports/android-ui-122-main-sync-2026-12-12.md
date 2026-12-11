# Issue122 — main synchronization and review readiness12/12/2026

Tuấn (`tuanqtb123-creator`), Codex hỗ trợ; independent reviewer **congtri2103**. Refs #122,
PR143. **Local synchronization/regression verification complete; independent review and
Leader acceptance remain PENDING.** No self-approval, PR merge or issue closure.

## Sources and commit preservation

- Original frozen main `cca2a658ee3cfcb362bc49351a17a98ea188ec91`; original test execution
  `d6e7ee0abd064103ddfb2dfb5cc79ff229e95371`; original pushed head `2426941a03f31bcd07189a4f9eee647a458d0cd1`.
- Initial synchronized/runtime main **`583a11fb1fd49804ce092928e3a4fb592ef187bb`**; clean integration/native execution
  **`42aa08085e875e48f30612ca49b73c78b03ebdac`**. A later documentation-only receipt commit preserves
  every tested production/test/tool blob; its final SHA and exact-head CI are recorded on PR143.
- Merge parents: original2426941 + main583a11f. No conflicts; computed merge tree
  `42b237088976dd3866e4586bbfdbf72f95f8942a` matches committed tree. Original15milestones
  and14feature blobs remain reachable/identical. New task work:2merge commits and1atomic
  report/receipt/impact commit;18task commits total.61incoming main-history commits are
  inherited, not new Tuấn milestones. No rebase/squash/force-push or manufactured commits.

## Incoming delta and impact

Frozen main→583a11f has33content paths:6native recovery test/shared-fixture files,2Python
preparation validator/test files,25documentation/evidence paths including contracts README.
Export-format changes are design/acceptance documentation, not implemented routes/renderers.
Android production/debug/network policy, Gradle pins, backend auth/session/export/domain,
pipeline/models/config/data, generated contracts, CI/workflows, acceptance runner/manifest,
process-death driver and backend fixture are byte-identical. No web/frontend implementation delta.
R106-01/R107-01, #112/#114 and f5a627e remain reachable and preserved; dcc8645 parser correction
arrives from main. PR124 is inherited without modification, not reimplemented in this task.

The [37-ID impact matrix](../testing/android-ui-122-sync-impact.json) keeps the original IDs,
original SHA/evidence roles, reason and rerun decisions. Five baseline/cleanup rows AFFECTED,
30rows initially UNCERTAIN because added network probes share package UID/AVD/backend state,
two rows UNAFFECTED. Full100suite verifies the uncertain cross-test interaction instead of
assuming isolation. B08 also gets fresh APK inspection. G03 alone reuses the historical6/6font
subset after exact production/subset/runner/fixture identity checks; **fresh font130% NOT_RUN**.
37/37applicable PASS comprises36fresh/static checks plus1historical-font applicability row;
it is not37native tests or an independent acceptance decision.

## Fresh execution on42aa080

| Verification | Result |
| --- | --- |
| Clean debug and unsigned-release, lintDebug/lintRelease, instrumentation compilation | PASS |
| JVM |78PASS,0fail/error/skip |
| Full API36x86_64 native suite |**100/100PASS**,0fail/error/skip; complete capture |
| Backend/pipeline |**673PASS**,0fail/error/skip |
| UI packet checker controls |14PASS included in backend total |
| PR124 preparation regressions |71PASS included in backend total |
| Portable Java |8core groups overlap78JVM +2supplementary host probes PASS |
| Ruff/check/format, contracts29, data150, repository/diff, APK security |PASS |
| Packet integrity |COMPLETE_REFERENCES,37PASS; not runtime/reviewer attestation |

Native100 includes the previous95methods and5incoming recovery methods; do not sum overlapping
counts or call this final121acceptance. Actual system Photo Picker PNG/JPEG/cancel/replace/clear/
rotation and actual DocumentsUI cancel/save run again. Permission/input/stale ordering cases
retain controlled/JVM classifications. Review null/empty/unreviewed/omission/integer0, CAS409/
manual comparison/no-replay, fresh context/RESUMED/stale-owner/revision/duplicate protections
retain their source assertions. No assertion/deadline/retry/production changes to obtain PASS.

Exact saved JSON: 438bytes, SHA256
`5f135f2f79fe2cdf19b8511bd944c727600b5ba2cb86b8dea78aee3f93601e8f`; document`60b60f2d582248758ef2e2e7a9cb47a0`,
run`77842942974d4990870aa83bdf623683`, revision2, confirmed,
integer0, same server bytes/receipt and file retained after logout. Exactly one exported event
is independently checked in SQLite; no second export with dropped timestamp used for equality.

Windows11/JBR21.0.10/Gradle8.13/SDK36/BuildTools35/API36x86_64/WHPX; native Tesseract
5.5.0.20241111 and pinned vie/eng hashes verified. Separate new AVD/backend/SQLite synthetic
fixtures, process-local Python3.14.5 imports from this checkout. Port18096 is auth/queued seed,
not OCR; port18098 uses native OCR. Native metadata proves exact42aa080/git_dirty=false/model
source. No gold/holdout used for inference or quality tuning.

## Historical applicability and limitations

Original88main/95test/6font/78JVM/602backend results retain their original source/date. The
original1,327-entry manifest SHA256 remains
`dd0ad02bf92b21ee78d76b91447d6bc262b36d898749da5cec95953ae5aa8653`;
all entries were rehashed before synchronization, with final preservation checked after execution.
Raw logs/XML/PNG/hierarchies/DB/APK remain outside Git in `runtime/pr143-main-sync-20261212/`.
The [receipt](../evidence/android-ui-122-sync-2026-12-12.json) identifies selected artifacts;
the runtime final manifest binds the retained files. Private paths are not public hosted evidence.
Historical failures remain in the old packet. Fresh setup warnings/readiness attempts are retained;
actual failed attempts, if any, must be interpreted from execution receipts, not hidden by reruns.

Network rules/settings/MediaStore/Downloads checked and restored; only owned docintel143sync
AVD and backend process trees stopped, sharedADB and original worktrees left intact. No raw
runtime/model/secret/database/APK committed. No API24/real-device/TalkBack/humanQA/OCR-quality/
holdout/production-release claim; automated screenshots are not human sign-off.

## Reviewer handoff and121coordination

**COORDINATION_PENDING:** Issue121 latest checkpoint/comments still describe preparation and
historical branch runs, not a new main runtime packet or agreement on frozen SHA. PR124 merging
does not complete121. Trí should compare the chosen121main with583a11f/42aa080, then rerun
affected source/model/runner/fixture cases before100aggregation. This task does not execute121
on Trí's behalf or edit PR124. UI122 readiness remains independently reviewable.

Tuấn pushes non-force after remote/head checks; PR143 description/comment retain final head,
exact Product/Android CI receipts and reviewer request. Trí reviews source preservation, full100
isolation/counters/actual-vs-controlled UI,37row applicability, artifact hashes and cleanup.
Leader retains integration/final acceptance;122/100 stay open, no self-approval.

## Concurrent main update and new reviewer input

Before push, main advanced to **`07b04a50e9b3eedd2e8efe17864901ccee6045b8`** via PR157.
Nine frontend-only paths and seven inherited commits were audited. Android/backend/pipeline/
contracts/scripts/data/config/workflow trees are unchanged from583a11f. A second merge has
parents documentation head51fbdada +main07b04a5 and includes this provenance refresh; no
production resolution. The native100/backend673 execution remains at42aa080 and applies by
source identity, not by claiming a new run on the final head. Total incoming delta is42paths
(33initial +9web); no Android rerun required for the web-only follow-up.

Tr?'s new [COMMENTED review6302952440](https://github.com/teamfuturetime/document-inteligence/pull/143#pullrequestreview-6302952440)
verified source and14checker controls but could not access the original raw packet. No
production defect was reported and no approval inferred. **RAW_EVIDENCE_HANDOFF =
PENDING_AUTHORIZED_CHANNEL**: a separate local bundle preserves original paths/manifests,
checks hashes and scans for sensitive data; no raw evidence in Git or external upload.
Owner will confirm an authorized channel with Tr?/Leader. Synchronization/CI may complete
while final independent evidence acceptance remains pending. Original review authority,
source attribution and the15milestone commits remain intact.
