# Current local OCR baseline and handoff — Issue #78

Measured 2026-12-02 by `tuanqtb123-creator` with Codex assistance. Refs
[#78](https://github.com/teamfuturetime/document-inteligence/issues/78), parent
[#40](https://github.com/teamfuturetime/document-inteligence/issues/40), downstream
[#79](https://github.com/teamfuturetime/document-inteligence/issues/79).

**Baseline measurement, not candidate acceptance.** Numeric quality targets remain OPEN;
no owner approval of product quality or subsequent API/Android phase is asserted. Independent
review, integration and Issue #78 acceptance are pending. This report does not close an issue.

## Packet map

| Milestone | Human-readable report | Machine-readable evidence |
|---|---|---|
| Environment / predeclared protocol | [Environment](environment.md) | [Inventory](../../evidence/ocr-baseline-2026-12-02/environment.json) |
| Data QA / frozen replay | [QA reconciliation](data-qa.md) | [Audit / seven fingerprints / replay](../../evidence/ocr-baseline-2026-12-02/data-qa.json) |
| Native development | [Development](development.md) | [Metrics, inputs, error/control OCR contexts](../../evidence/ocr-baseline-2026-12-02/development.json) |
| Native validation | [Validation and comparison](validation.md) | [Metrics, inputs, paired differences](../../evidence/ocr-baseline-2026-12-02/validation.json) |
| Final reproducibility / handoff | This report | [Artifact hashes and verification receipt](../../evidence/ocr-baseline-2026-12-02/packet.json) |

The fifth milestone consolidates the four completed evidence milestones without relabeling
their source SHAs. Raw reports/predictions stay in ignored runtime. The safe committed JSON
contains complete aggregate/per-field/per-type metrics, provenance, membership, counts,
exclusions, error records and nine development source/OCR contexts. It contains synthetic
content only, no credentials/uploads/model weights/runtime database.

## Source, observed runtime and protocol

| Item | Actual identity |
|---|---|
| Latest fetched base at start / packet verification | `35e7776bf5dda3579318a8401b44d4f07dc79286` |
| Branch | `test/78-current-local-baseline` |
| Inventory source, clean | `35e7776bf5dda3579318a8401b44d4f07dc79286` |
| QA source, clean | `8acac4b3cd926175a79d820e7fb407d9deef0c26` |
| Development inference source, clean | `87a85ee96ebeebf57f19c549cc55406812ea5212` |
| Validation inference source, clean | `cd0c70ed9920ade685510fc053616ce1cede0b69` |
| Final packet verification source, clean | `75dd64b4b13745bc0ea6ca7f73eaed71ca4d89df` |
| Windows | Windows 11 Home/Core, 25H2, build 26200.9974; inventory retains raw registry ProductName `Windows 10 Home` and observed platform separately |
| Python / uv / Git | 3.14.5 / 0.12.22 / 2.52.0.windows.1 |
| Native engine | Tesseract 5.5.0.20241111; CPU AMD64, detailed processor in inventory |
| Models | tessdata_fast `87416418657359cb625c412a48b6e1d6d41c29bd`; vie/eng pinned hashes verified |
| Default / no-score | PSM6, OEM1, vie+eng, scale1, rotation0, no autocontrast; only score-abstention threshold/config identity differs (0.5 versus 0.0) |
| Pipeline source digest | `e1c5c460d1bd6f5bc4564565ce031797e85f4a4ea2b6f69fe187b6a84f67bf48` for all 240 document executions |
| Manifest | product-synthetic-1.0.0, `3e5cf4c039b7c4f678ba3a5c3ac39a8b0aa7b921f9d1923b2040053f04d3ccdb` |
| Node / npm observed, not used for inference | 24.13.0 / 11.6.2; no local frontend suite claim |

Full model/config/rules/normalization/lock/manifest/source file hashes are in the inventory.
Git differences in measurement SHAs are completed documentation/evidence commits, not changed
inference. Protected backend/pipeline/config/scripts/data assets/frozen runs/contracts/CI and
frontend paths were checked unchanged against base main. Only dataset-card/protocol prose is
reconciled to existing human-QA confirmation; evaluator/split semantics stay unchanged.

[Owner operational authorization](https://github.com/teamfuturetime/document-inteligence/issues/76#issuecomment-7336105477)
allows baseline dev/validation before policy PR #90 merges or #76 closes. It does not authorize
test tuning or numerical quality claims. The existing [evaluation protocol](../../ml/evaluation-protocol.md)
governs strict type/diacritic/zero matching, absent versus unreadable, null denominators and
machine predictions before review. Four variants/splits were recorded before measurement;
there was no expanded sweep, candidate selection or production-default change.

## Results

Four native runs, all exit 0: 240 document executions on **120 unique documents** (90
development and 30 validation, each run twice). These are not 240 independent samples.

| Split / variant | Present correct/support | Micro P / R / F1 | Absent extra/support | Unreadable abstain/support | CLI seconds |
|---|---|---|---|---|---|
| Development default | 525/530 | 0.992439 / 0.990566 / 0.991501 | 0/6 | 4/4 | 99.9941 |
| Development no-score | 525/530 | 0.992439 / 0.990566 / 0.991501 | 0/6 | 0/4 | 98.9000 |
| Validation default | 174/176 | 0.994286 / 0.988636 / 0.991453 | 0/2 | 2/2 | 33.3433 |
| Validation no-score | 174/176 | 0.994286 / 0.988636 / 0.991453 | 0/2 | 0/2 | 32.9807 |

| Type / split (default) | Documents | Present correct/support | Document exact / eligible | Excluded documents |
|---|---|---|---|---|
| Invoice development | 45 | 217/220 | 38/40 | 5 |
| Application development | 45 | 308/310 | 40/40 | 5 |
| Invoice validation | 15 | 71/73 | 12/13 | 2 |
| Application validation | 15 | 103/103 | 13/13 | 2 |

Detailed twelve-field tables and latency distributions appear in the split reports/JSON.
Unreadable fields are excluded from readable-value matching, so aggregate equality hides
abstention differences. All six unreadable cases across dev/validation are null in default
versus `ee` in no-score; paired OCR tokens/geometry are equal within each split. No-score is
a fixed diagnostic baseline, not a newly accepted replacement. No business validation result
is used as evidence that OCR matched the source image.

## Data QA and historical comparison

- Data checker PASS: 6 fixtures (contract checks), 150 product parents; product audit unchanged
  from #5. Six template families overlap splits; 90/30/30 membership and parent grouping retained.
- Seven #5 fingerprints match. Previous human QA is completed for **18 images/108 fields**,
  not all 150 images/900 fields. Direct [member confirmation](https://github.com/teamfuturetime/document-inteligence/issues/5#issuecomment-7002179423)
  and [Leader acceptance](https://github.com/teamfuturetime/document-inteligence/issues/5#issuecomment-7003477309)
  are cited; no fresh human visual inspection is claimed here.
- Frozen regression PASS: 30 historical recorded test documents, `new_inference=false`.
  The replay checks old predictions/labels for evaluator drift. **No new test/holdout inference,
  selection or tuning** was run. This authorized replay is distinct from opening a new holdout
  for candidate assessment; it is not counted in the 240 new native document executions.
- Current development no-score, validation no-score and validation default aggregate counts
  match the corresponding historical development-baseline, validation-baseline and
  validation-selected reports. Historical engine was 5.4.0.20240606 with different source/config
  identity. Equal counts are not proof all historical tokens/predictions match, or an isolated
  engine-effect measurement. Historical artifacts were only read, never regenerated/updated.

## Reproduction and artifact access

Set up the locked environment and verify existing model pins as in [environment](environment.md).
Run data checks/replay as in [data QA](data-qa.md), then the four exact evaluator commands in
the split reports. Use a fresh output directory for every run. The artifact receipt lists each
run ID, source SHA, command, output and full report/prediction SHA256; committed safe JSON
hashes allow the reviewer to verify the handoff itself. Recomputed run timestamps/latencies
will change byte hashes; do not expect bit-identical whole reports on a new run.

On the execution machine, checkout location relative to the original user repository is
`runtime/issue78-20261202/checkout/`; raw runs live below that checkout's
`runtime/evaluation/issue78-20261202-{development,validation}-{default,no-score}/`.
Setup logs, command receipts, raw audits and temporary orchestration probes are in the parent
`runtime/issue78-20261202/`. These runtime files are local and **not available merely by
cloning the PR**. Reviewers can use committed summaries/contexts immediately and reproduce
full predictions with the unchanged CLI; raw local copies are retained with hashes for handoff.

No new repository evaluator/helper/inference infrastructure was added. Local temporary
orchestration calls the existing CLIs and checks report/record equality, membership, pinned
metadata and hashes; it is not a replacement evaluator. All raw model predictions contain
tokens/boxes, and nine safe development contexts are exported in committed evidence.

## Handoff to #79

Development-only `runs.default.metrics.error_records` lists five automatic symptoms:
two seller-name mismatches, one total-amount missing value and two faculty mismatches.
They remain **UNTRIAGED**. `runs.default.development_contexts` provides source path/hash,
gold statuses/expected values, typed predicted/raw values, reason codes, evidence token IDs,
full OCR tokens/confidence/boxes and preprocessing dimensions/frame. Correct fully-present,
absent and unreadable controls are included; sample IDs/hashes are sufficient to open the
already-tracked synthetic PNG/annotation. No new root-cause classification or fix is claimed.

#79 should inspect those development sources/tokens before proposing bounded experiments;
keep OCR/geometry, mapping, normalization, confidence and validation symptoms separate.
Do not turn validation errors into additional development cases or use historical holdout
records to select changes. #80/#81/#82/#83 candidate work remains separate. This handoff
does not acknowledge assignments or review on behalf of another member.

## Verification, limits and remaining gates

Local checks on clean packet-verification source `75dd64b`:
40 focused evaluator/data-audit/manifest tests PASS (2.17 s), Ruff check PASS, Ruff format
PASS (124 files), contracts check PASS (29). Data audit/frozen replay and four native runs
passed at the source SHAs above. Repository/diff checks run for each completed milestone;
final exact-head checks and CI status belong in the PR publication record, not an invented
runtime result in this report. Full `dev.py check`, browser, web-native acceptance and Docker
are NOT RUN locally for these evidence/docs changes; unchanged application regressions still
require Product CI on the final PR head.

Limits: self-designed synthetic typed documents; template overlap; sample-only human QA;
no unseen-layout, real-document, handwriting/multi-page, PDF/web workflow or calibrated
confidence claim. One observation per fixed variant/split, OS caches uncontrolled, per-document
native process overhead included; no latency significance claim or generalization guarantee.
No model/gold/split/font/generator/rules/default changes, fixture fallback, test tuning,
new data collection, secrets in committed artifacts or merge. Independent review and
integration remain required. Reviewer proposed: `NhatquangPham` (valid account/write access;
review acceptance not yet confirmed). Owner quality target and phase authority stay OPEN/Pending.
