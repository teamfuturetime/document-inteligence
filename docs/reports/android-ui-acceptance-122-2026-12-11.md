# Issue122 post-integration Android UI acceptance

Owner **tuanqtb123-creator**, Codex-assisted. Independent reviewer **congtri2103: PENDING**.
Refs [Issue122](https://github.com/teamfuturetime/document-inteligence/issues/122), not Closes.
Local execution complete; integration/issue closure and final100 acceptance are not declared.

## Source and dependencies

Frozen main **`cca2a658ee3cfcb362bc49351a17a98ea188ec91`** is the actual PR108 merge,
parents b7de655 + f0450a6, tree69577b3fd346393bd812f57bd1e6cac1a3140964.
#105/#106/#107/#108/#110 and corrections112/114/f5a627e are ancestors. R106-01/R107-01
and both111 corrections remain. Runner/tests/driver/runbook now exist on main.
Test execution commit **`d6e7ee0abd064103ddfb2dfb5cc79ff229e95371`** is a test-branch commit,
not main. Subsequent documentation/receipt commits preserve all tested source blobs.
Production Android main/debug/release, dependency pins, backend/src, pipeline, contracts,
data/config/models and workflows are byte-identical with frozen main. Only tests/tooling/docs added.

See [baseline](../testing/android-ui-122-baseline.md), [37-case mapping](../testing/android-ui-122-matrix.md),
[execution runbook](../../android/docs/ui-acceptance-122.md), [failures/limits](../testing/android-ui-122-failures-and-limits.md)
and [typed receipt](../evidence/android-ui-122-2026-12-11/receipt.json).

## Fresh execution and non-overlapping interpretation

| Execution | Source | Result |
| --- | --- | --- |
| Clean original full native baseline | actual main cca2a65 | 88PASS/0failure/error/skip |
| Clean debug + unsigned release/lintDebug/lintRelease/JVM/instrumentation compile | test19c318e | PASS;78JVM/0failure/error/skip |
| Final test-source build/lint/regression verification | testd6e7ee0 | PASS; unchanged JVM tasks reuse the prior clean78XML |
| Full native suite with complete captures | clean testd6e7ee0, attempt2 | 95PASS/0failure/error/skip |
| Font130% picker/review/actual DocumentsUI subset | clean testd6e7ee0 | 6PASS/0failure/error/skip; settings restored exactly |
| Backend/pipeline regression | test branch268f3cf..5410e04 | 602PASS; code attribution below |
| Packet integrity controls | test branch | 14PASS, included in602 |
| Portable Java8 core | same production source | 8groups overlap JVM;2supplementary host probes PASS |
| Ruff/check/format, contracts29, manifest150samples, fixture-contract evaluator, repository/diff | explicit task-checkout PYTHONPATH | PASS after disclosed format/ROOT correction |

The native95 comprises original88 plus seven new methods: four actual picker workflows,
one persisted-value API supplement, one UI smoke/export-evidence workflow and one CAS-history
supplement. Do not add focused/full/font counts or treat rows as independent test executions.
Backend602 started at268f3cf while Android-only milestones continued; backend/src/pipeline did
not change. The only Python-test drift was formatting, proven AST-equivalent;14controls reran
after correction. Original command heads/logs are retained. Exact final-head clean CI is recorded
on the PR after push, independently of local counts. Fixture evaluation is not an OCR benchmark.

## Runtime and observations

Windows11/Ultra5 125H, JBR21.0.10, Gradle8.13, SDK36/build-tools35, AOSP API36x86_64,
Emulator36.5.11/WHPX. Dedicated AVDdocintel122 and new loopback session18096/native-OCR18098
FastAPI/SQLite runtimes. Tesseract5.5.0.20241111, pinned vie/eng hashes and model revision874164...
rehashed. PSM6/scale1/rotation0/autocontrastfalse/minimum score0.5/config3615bd... retained.
Full95 produced12 successful model OCR runs with exactd6e7ee0/git_dirty=false metadata; font subset
produced2. This is workflow evidence on permitted synthetic input, not model quality evaluation.

Actual system MediaProvider Photo Picker: PNG/JPEG, exact raw URI bytes/MIME/SHA, independently
decoded preview, cancel Empty/Ready without changing selection/revision, replace/clear, rotation
and recreation. JPEG is generated on Android from the existing synthetic PNG; its actual hash
differs from the prepared Pillow JPEG and is recorded separately. No dataset/split change.
Permission/input-error cases are explicitly controlled providers, not real user grant-revocation proof.

Native real OCR/backend and UI: explicit-null delete/save/reload, machine prediction unchanged,
required-invalid confirm blocked, integer0 retained. API supplement records saved empty versus null,
unreviewed restoration and omitted field preservation. Effective normalization is distinct from raw
saved decisions. CAS supplement records actual remote edit/stale409, draft across recreation,
manual comparison, unchanged history through keep-local/read-only refresh and an explicit save
to the next revision. Existing stale owner/run/revision and no-replay component tests remain separate.

Actual DocumentsUI cancel/save: verified rebind, unchanged history on cancel, server-byte receipt
identity/hash/0, and saved file retained after logout. The retained438-byte JSON is SHA256
**8daf8e75c9ce1095754d126d80921db55ac66f3c42f9fd2930c8d0a17191505a**,
document24812b966750423a801fc0c8e0925a10/run856ccf756c554ce0bd484fd498c95400/revision2/confirmed.
The matching backend document has one exported event. Same response/receipt compared; no
second exported_at value discarded to force equality. Only task-created destination cleaned up.

STARTED/result-before-RESUME, early owner verification, fresh context read and stale/cancel/duplicate
callbacks use declared real-Activity/backend + controlled-destination/JVM oracles. Actual chooser
proof is separate. No assertion/deadline/retry weakened. Settings/network rules restored, created
MediaStore rows and Downloads cleaned; owned AVD/backend stopped and ports closed. Shared ADB,
historical AVDs/worktrees/models and original root workspace preserved.

## Matrix, artifacts and review

The original37 IDs map1:1 to current results: **37PASS/0FAIL/0PENDING/0NOT_RUN** within their
declared static/inventory/native/system-UI/controlled/JVM scopes. This is not37native tests or
reviewer/Leader acceptance. Original preparation packet and hashes remain intact; fresh packet:
`runtime/issue122-postintegration-20261211/execution-cca2a65/`.

Read ACCEPTANCE-MATRIX-CURRENT.md, acceptance-results.json, results-summary.json,
ARTIFACT-SHA256.json, native-provenance.json, visual-inspection.json and cleanup.json.
Raw XML/logs/PNGs/hierarchies/bytes and failed attempts stay outside Git; selected actual hashes
are pinned in the typed receipt. Raw artifacts are local, not implied publicly downloadable.
Packet checker returned COMPLETE_REFERENCES,56verified files, without attesting native correctness
or independent approval. The broader manifest hashes1223artifacts at execution snapshot.

Codex actually inspected named JPEG preview, font130% landscape preview/review and DocumentsUI
Save captures. Full-stage hierarchy/native/byte assertions are separate from this visual subset.
No human sign-off, TalkBack/API24/real-device/production-release/OCR-quality/holdout claim.
Historical SystemUIANR/20-second save timeout remains disclosed, not declared permanently fixed.
Initial harness/capture/collector/format/ROOT failures are retained with corrections, not hidden.

Thirteen implementation/tooling/baseline milestones plus failure/limit and results/receipt milestones
are meaningful commits; existing complete tests were reused rather than padding to18-25. Execution-only
milestones live in the runtime log. No empty/revert/backdated commits or raw runtime artifacts committed.

Tri reviews this packet/PR; do not self-approve, merge or close122/100/111. #124 remains separate,
not a mandatory dependency for this UI scope. #121's recorded checkpoint37408b3 has not been claimed
agreed to this baseline: compare production/model/config/runner/test delta and rerun affected cases
before #100 aggregation. Leader retains integration and final acceptance decisions.
