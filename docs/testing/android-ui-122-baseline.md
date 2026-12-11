# Issue 122 post-integration source baseline

Owner: `tuanqtb123-creator`, assisted by Codex. Independent reviewer: `congtri2103`.
Refs [Issue122](https://github.com/teamfuturetime/document-inteligence/issues/122).

Frozen main: **`cca2a658ee3cfcb362bc49351a17a98ea188ec91`**. This is the actual merge of
[PR108](https://github.com/teamfuturetime/document-inteligence/pull/108), not its feature-branch head.
Parents: `b7de65529cc85f7b9823e5abd723302369979423` and
`f0450a6aff7fc4552aca6ae2acaeb470e9ad3a52`. Git tree is
`69577b3fd346393bd812f57bd1e6cac1a3140964`, identical to reviewed PR108.
The merge happened at 2026-12-11T10:36:10Z (17:36:10 Asia/Saigon).

## Dependency and production identity

| Dependency | Actual main integration |
| --- | --- |
| PR105 picker | `e48b1ce229b4ef5c721fda0db40e0c3ab48547c7` |
| PR106 session | `b7de65529cc85f7b9823e5abd723302369979423` |
| PR107 upload | `28f968e27adf6c1cc16ac5d632727d1ccaa18c10` |
| PR110 review/export | `20b6c296e88a02d9664baf07bfbd40b807584ebe` |
| PR108 acceptance | `cca2a658ee3cfcb362bc49351a17a98ea188ec91` |

All feature heads and merge commits above are ancestors of frozen main. PR112 and PR114
reach main through PR110. `f5a627e` synchronization is an ancestor too. Main now contains
AcceptanceTestRunner, NativeSystemPickerTest, NativeReviewExportTest, expanded
NativeDocumentsUiTest, process-death driver and runbook. Source dependency gate is READY.

Full-tree identity with reviewed `f0450a6` preserves R106-01 synchronous logout invalidation,
R107-01 bounded provider/deadline/cleanup, and both #111 corrections: verified rebind after
cancel and pending result until RESUMED plus fresh identity/context read. Source identity
does not itself establish post-merge runtime PASS.

The task branch is `test/122-android-main-ui-export`, created from this frozen main.
Any subsequent task commits add tests/tooling/evidence only. Record execution commit separately;
verify `android/app/src/main`, debug/release configuration, backend, pipeline, contracts,
models/config/rules and workflow identity against frozen main before final handoff.

## Execution and evidence boundary

Existing prepared packet `runtime/issue122-postintegration-20261211/` remains immutable.
Continuation artifacts are in its `execution-cca2a65/` subdirectory. Its initial 37 rows
remain mapped by ID; no omitted NOT_RUN cases or combined overlapping counts.

The preceding 78-JVM/88-native PR108 re-review at f0450a6 is historical PR-head evidence.
Fresh commands on cca2a65 and later test-only commits get their own receipts/XML/logs.
Pinned native runtime: Windows11/JBR21/Gradle8.13/SDK36/BuildTools35/API36 x86_64/WHPX,
Tesseract5.5.0.20241111 and tessdata_fast revision87416418657359cb625c412a48b6e1d6d41c29bd.
Model/input/tool bytes and live-device provenance are rechecked in the runtime packet.

## Coordination and remaining authority

PR124 remains open and supplies recovery probes for Tri's Issue121; it is not required by
the independently executable picker/review/export UI criteria here. This branch does not copy,
edit or certify PR124. Issue121's recorded checkpoint is37408b3; cca2a65 is proposed for a shared
baseline, not assumed agreed. Before Issue100 aggregation, compare both packet SHAs, production,
model/config and runner/test deltas; rerun affected cases. Tri reviews122 separately.

This packet does not close122/100/111 or certify complete Android acceptance, API24,
real device, TalkBack, human visual QA, OCR quality, holdout or production release.
Leader retains integration and final acceptance decisions.
