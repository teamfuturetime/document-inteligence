# Native validation baseline and fixed comparison

Refs [#78](https://github.com/teamfuturetime/document-inteligence/issues/78).
Measured at clean source `cd0c70ed9920ade685510fc053616ce1cede0b69`, after committing the
[development milestone](development.md). Only evidence/docs changed between measurement SHAs;
pipeline digest, evaluator, models, rules and effective configs match the [inventory](environment.md).
The two predeclared variants each processed 30 synthetic documents (15 invoice/15 application),
exited 0 and passed all-record provenance/report reconciliation. No validation tuning, candidate
selection, new holdout inference or fixture fallback.

## Commands and artifacts

```powershell
uv run --project backend --locked python scripts/evaluate_model.py --split validation --output runtime/evaluation/issue78-20261202-validation-default
uv run --project backend --locked python scripts/evaluate_model.py --split validation --output runtime/evaluation/issue78-20261202-validation-no-score --config configs/pipeline-baseline.json
```

[Structured validation evidence](../../evidence/ocr-baseline-2026-12-02/validation.json)
contains commands, timestamps, run identities, full metrics/breakdowns/errors, sample hashes,
token hashes, raw report/prediction hashes and latency summaries. These are new outputs;
historical frozen runs remain untouched. Validation errors remain automatic symptoms, not
inputs for this task to tune rules or select future experiments. #79 receives development
contexts separately; do not treat validation as an additional development set.

| Variant | Run ID | CLI wall seconds | Mean / p95 pipeline seconds |
|---|---|---|---|
| Default | `cdb639a6bc58410bbb28584793ac791f` | 33.3433 | 1.0767 / 1.1618 |
| No-score | `7af9264fdcd243d8b2e543cab5e44c6c` | 32.9807 | 1.0653 / 1.1808 |

Caches uncontrolled, serial native subprocesses/probes; latency is not a controlled cold-start,
load or significance study. See inventory for toolchain/hardware and timing boundaries.

## Counts and split comparison

| Split / type (default) | Documents | Present correct/support | TP / FP / FN | Precision / recall / F1 | Absent extra/support | Unreadable abstain/support |
|---|---|---|---|---|---|---|
| Development all | 90 | 525/530 (0.990566) | 525/4/5 | 0.992439 / 0.990566 / 0.991501 | 0/6 | 4/4 |
| Validation all | 30 | 174/176 (0.988636) | 174/1/2 | 0.994286 / 0.988636 / 0.991453 | 0/2 | 2/2 |
| Validation invoice | 15 | 71/73 (0.972603) | 71/1/2 | 0.986111 / 0.972603 / 0.979310 | 0/1 | 1/1 |
| Validation application | 15 | 103/103 (1.000000) | 103/0/0 | 1 / 1 / 1 | 0/1 | 1/1 |

Validation has 180 fields: 176 present, 2 absent, 2 unreadable. Both variants have the same
readable-field and absent counts, while no-score abstains on **0/2** unreadable fields versus
default **2/2**. OCR tokens/geometry are identical across paired variants; field differences
are only `hoa_don_021.seller_name` and `don_de_nghi_021.student_id` (default null, no-score `ee`).
Equal micro scores do not imply equal abstention behavior. No-score does not replace default.

Document exact match is 25/26 eligible (invoice 12/13, application 13/13); four documents are
excluded due to required absent/unreadable fields. Unreadable values are excluded from value
matching and reported separately. Zero denominators remain null, with support shown. Splits
have different documents/support, so development versus validation is descriptive, not a
paired causal comparison or evidence of generalization to unseen templates.

| Field | Development correct/present | Validation correct/present | Validation FP/FN | Validation absent/unreadable |
|---|---|---|---|---|
| invoice_number | 45/45 | 15/15 | 0/0 | 0/0 |
| invoice_date | 45/45 | 15/15 | 0/0 | 0/0 |
| seller_name | 38/40 | 12/13 | 1/1 | 1/1 |
| total_amount | 44/45 | 14/15 | 0/1 | 0/0 |
| currency | 45/45 | 15/15 | 0/0 | 0/0 |
| full_name | 45/45 | 15/15 | 0/0 | 0/0 |
| student_id | 40/40 | 13/13 | 0/0 | 1/1 |
| date_of_birth | 45/45 | 15/15 | 0/0 | 0/0 |
| class_name | 45/45 | 15/15 | 0/0 | 0/0 |
| faculty | 43/45 | 15/15 | 0/0 | 0/0 |
| request_content | 45/45 | 15/15 | 0/0 | 0/0 |
| request_date | 45/45 | 15/15 | 0/0 | 0/0 |

All records agree on engine 5.5.0.20241111, pinned model hashes, manifest, config per variant,
rules, Python/Pillow/Pydantic and pipeline digest. Source commit and run ID/time/input hashes
differ as expected; there is no unexplained runtime/config drift. Two validation symptoms
(`total_amount` missing and `seller_name` value mismatch) remain UNTRIAGED, with full automatic
error records preserved. No root-cause assertion is made here.

Raw report SHA256: default `c3b437763ef0a5ef2330276a5d1e22d935f750250f08a2e25d4e35e997ab130f`,
no-score `08c2f0754b6ce9e244cafdfa4f7a996340301c60169a6afce018e9d0cf17f8af`.
Raw predictions SHA256: default `e65aaca213301ec1b5df1365cb2e211c4bcf7f50e36e5bec3183fcb93e8e4bae`,
no-score `684bbdadbbf9925f76529f77da0ef7eff8b6be0b7a4ab648d6601d5efc74638e`.

No numerical product quality target has been approved by the owner. These measurements do
not accept a candidate or open any subsequent phase. Template overlap, human-QA sample and
synthetic-only limitations from [data QA](data-qa.md) remain in effect.
