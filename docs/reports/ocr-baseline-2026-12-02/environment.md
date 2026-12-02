# Current local baseline — environment and measurement plan

Refs [#78](https://github.com/teamfuturetime/document-inteligence/issues/78), parent
[#40](https://github.com/teamfuturetime/document-inteligence/issues/40). Collected by
`tuanqtb123-creator` with Codex assistance on 2026-12-02, not independent reviewer evidence.

## Source and authorization

Initial clean source and latest fetched main:
`35e7776bf5dda3579318a8401b44d4f07dc79286`. Work takes place on
`test/78-current-local-baseline` in an isolated worktree; the user's checkout is preserved.
[Owner authorization](https://github.com/teamfuturetime/document-inteligence/issues/76#issuecomment-7336105477)
permits inventory, data audit, frozen replay and native development/validation under the
existing [evaluation protocol](../../ml/evaluation-protocol.md), before policy PR #90 merges.
It does not approve a candidate, quality threshold or API/Android phase.

[Machine-readable inventory](../../evidence/ocr-baseline-2026-12-02/environment.json)
records observed Windows/build/hardware, dependencies, source and protected tree IDs,
pipeline source digest, input manifest, config/rules/normalization/model hashes, and the
four existing historical run identities. Hashes are computed from bytes, not copied from
README versions. This milestone is inventory, not a new inference result.

## Observed native prerequisites

- Existing Python **3.14.5**, uv **0.12.22**, Git **2.52.0.windows.1**; backend dependencies
  synchronized in an isolated `.venv` from `backend/uv.lock` using `uv sync --locked`.
- Existing Tesseract **5.5.0.20241111** at `E:/Program Files/Tesseract-OCR/tesseract.exe`.
  Its existing `tessdata` directory is selected explicitly through `DOCINTEL_TESSDATA_DIR`.
  No model download, replacement or global Python change.
- `probe()` verified both pinned models at revision `87416418657359cb625c412a48b6e1d6d41c29bd`:
  vie `79df64caf7bcfb2a27df5042ecb6121e196eada34da774956995747636d5bfa1`;
  eng `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2`.
- OEM1, languages `vie+eng`, PSM6, rotation0, scale1, no autocontrast, 300 DPI;
  native adapter enforces `OMP_THREAD_LIMIT=1`. No fixture provider or fallback.
- Default effective config SHA256:
  `3615bd047d1f1e3897482040368f991002d12cfc9bc2e8a9591e871308d1b5ff`.
  Existing no-score config SHA256:
  `ba61c4cf38af6a4c2156edc02c67caa97372112939e7f4cc60cb05052bd55e2e`.
  These are canonical effective-config hashes, distinct from JSON file byte hashes.

The shell's bare Python was 3.13.7 and uv was absent from PATH; use the existing pinned
interpreter/uv explicitly rather than changing system software. Initial environment discovery
failed until these executable paths were resolved; no OCR measurement failed or fell back.

## Predeclared measurements

Exactly four native runs: default and existing `configs/pipeline-baseline.json` on each of
development and validation. The latter changes score abstention from 0.5 to 0.0 (and config
identity), not OCR recognition/preprocessing/rules/model pins. This fixed comparison exposes
abstention effects; it is not validation tuning or candidate selection. No additional sweep.

Outputs, all new relative to the isolated checkout:

```text
runtime/evaluation/issue78-20261202-development-default
runtime/evaluation/issue78-20261202-development-no-score
runtime/evaluation/issue78-20261202-validation-default
runtime/evaluation/issue78-20261202-validation-no-score
```

Before each inference run, record the current clean commit. Later source SHAs will include
completed evidence-only milestones; protected data/pipeline/config/evaluator hashes must
remain unchanged. Raw predictions/reports stay in ignored runtime; publish safe summaries,
sample identities, hashes and reproducible commands. Predictions contain OCR tokens/geometry.
The evaluator passes only image bytes and document type into inference, reading labels for
scoring after each prediction. No production default, gold, split or model will be changed.

## Reproduction prerequisites and limits

From a clean task checkout with Python/uv on PATH and the existing pinned model directory:

```powershell
uv sync --project backend --locked
$env:DOCINTEL_TESSERACT_EXECUTABLE = 'E:/Program Files/Tesseract-OCR/tesseract.exe'
$env:DOCINTEL_TESSDATA_DIR = 'E:/Program Files/Tesseract-OCR/tessdata'
uv run --project backend --locked python scripts/evaluate_model.py --help
uv run --project backend --locked python scripts/audit_product_data.py --help
```

Use locally installed paths on another machine and verify the same pins. No user's `.env`,
runtime DB or uploads are reused. OS caches are uncontrolled; runs will be serial, with one
native subprocess per document plus metadata/model probes. Latency is pipeline elapsed time,
not a controlled cold-start, web load or hardware-independent benchmark. Historical frozen
replay is explicitly `new_inference=false`; it is permitted evaluator regression on existing
test artifacts, not new holdout inference or evidence used to choose a configuration.
