# Native development baseline

Refs [#78](https://github.com/teamfuturetime/document-inteligence/issues/78).
Measured at clean source `87a85ee96ebeebf57f19c549cc55406812ea5212`, using the
[predeclared environment/configs](environment.md). Tesseract 5.5.0.20241111, pinned vie/eng,
90 synthetic documents (45 of each type); labels are read only by the evaluator after inference.
Both runs exited 0, with no fallback or failed document. No holdout inference or parameter search.

## Commands and evidence

```powershell
uv run --project backend --locked python scripts/evaluate_model.py --split development --output runtime/evaluation/issue78-20261202-development-default
uv run --project backend --locked python scripts/evaluate_model.py --split development --output runtime/evaluation/issue78-20261202-development-no-score --config configs/pipeline-baseline.json
```

Outputs must not already exist. Reproduction gets a new run ID, timestamps/latencies and hence
different whole-artifact hashes; compare membership/config/provenance/counts as well as bytes.
[Structured evidence](../../evidence/ocr-baseline-2026-12-02/development.json) includes execution
receipts, exact run IDs, generated timestamps, report/prediction hashes, per-field/type metrics,
sample input/annotation hashes, token hashes and development source/token/geometry contexts.
All 90 records per variant were checked for clean commit, pinned engine/models/config/rules,
input membership/hash, unchanged pipeline digest and report recomputation from predictions.

| Variant | Run ID | CLI wall time | Mean / p95 pipeline seconds |
|---|---|---|---|
| Default | `68288a0251ac40fb9cf00367efc7f81f` | 99.9941 s | 1.0968 / 1.3139 |
| No-score | `c29ffec786d7416abed25f30c30383f8` | 98.9000 s | 1.0855 / 1.2213 |

Pipeline elapsed includes per-document metadata/model probes and subprocess decoding/OCR;
CLI wall also includes evaluation/serialization/uv startup. Caches are uncontrolled and these
serial measurements do not establish a statistically significant speed difference.

## Counts, support and exclusions

| Documents / variant | Present correct/support | TP / FP / FN | Precision / recall / F1 | Absent extra/support | Unreadable abstain/support |
|---|---|---|---|---|---|
| All 90, default | 525/530 (0.990566) | 525/4/5 | 0.992439 / 0.990566 / 0.991501 | 0/6 | 4/4 |
| All 90, no-score | 525/530 (0.990566) | 525/4/5 | 0.992439 / 0.990566 / 0.991501 | 0/6 | 0/4 |
| Invoice 45, default | 217/220 (0.986364) | 217/2/3 | 0.990868 / 0.986364 / 0.988610 | 0/3 | 2/2 |
| Application 45, default | 308/310 (0.993548) | 308/2/2 | 0.993548 / 0.993548 / 0.993548 | 0/3 | 2/2 |

Both variants have 540 label fields: 530 present, 6 absent, 4 unreadable. Unreadable is
excluded from value matching, with abstention reported separately; equal micro accuracy
does **not** mean equal behavior on unreadable fields. Document exact match is 78/80 eligible
(invoice 38/40; application 40/40); ten documents with absent/unreadable required fields are
excluded. This exclusion can hide field errors in otherwise ineligible documents; use field
metrics/error records too. Zero denominators remain null with support retained.

| Field | Correct / present | FP / FN | Absent / unreadable support |
|---|---|---|---|
| invoice_number | 45/45 | 0/0 | 0/0 |
| invoice_date | 45/45 | 0/0 | 0/0 |
| seller_name | 38/40 | 2/2 | 3/2 |
| total_amount | 44/45 | 0/1 | 0/0 |
| currency | 45/45 | 0/0 | 0/0 |
| full_name | 45/45 | 0/0 | 0/0 |
| student_id | 40/40 | 0/0 | 3/2 |
| date_of_birth | 45/45 | 0/0 | 0/0 |
| class_name | 45/45 | 0/0 | 0/0 |
| faculty | 43/45 | 2/2 | 0/0 |
| request_content | 45/45 | 0/0 | 0/0 |
| request_date | 45/45 | 0/0 | 0/0 |

Counts above describe both variants on readable/absent fields; their four differences are
unreadable fields. Full macro/confidence-bucket/per-type details are in structured evidence.
Confidence remains heuristic, not calibrated probability.

## Fixed default versus no-score observation

Paired IDs and all OCR tokens/geometry are equal across the two fresh executions. Four field
outputs differ: `hoa_don_002/059.seller_name` and `don_de_nghi_002/059.student_id` are null
under default, versus the spurious string `ee` under no-score on the obscured regions.
No other field output differs. These are observed abstention effects, not a new selected
candidate, a claim of OCR improvement or a change to production defaults.

Five automatic readable-field symptoms remain **UNTRIAGED** for #79:
`hoa_don_012.seller_name`, `hoa_don_039.seller_name`, `hoa_don_039.total_amount`,
`don_de_nghi_002.faculty`, `don_de_nghi_059.faculty`. The packet supplies expected/predicted
values, input hashes, source paths and OCR/evidence token boxes. It also includes deterministic
fully-present/correct, absent and unreadable controls. No root cause or new human visual QA is
claimed in this measurement issue.

Raw report hashes (SHA256): default `d5cdf8e56663f9207fd93cb97ae686612f644c1c2d89108b82a6eabfd1a09206`,
no-score `37021f2787ce2b025d0c97f6d17096289897efeeb67553d19f407f88d9998bc1`.
Raw predictions hashes: default `9e5489de8bbfd7a152c665b9d1831131e906de84f83dcb6eb9b2735b8c1b57fd`,
no-score `d22649e3c1ae111607ce2053f306ba0bf70d9c2ad7abcb2e5c50ccabaf04e4a5`.
Raw files remain under the named ignored runtime outputs in this worktree. Safe synthetic
contexts are committed to support #79 without committing runtime DBs/uploads/model weights.

Only synthetic template families already shared across splits were measured. This is not
unseen-layout, real-invoice, PDF/web, calibrated confidence, quality-target or independent
review acceptance. See [data QA limits](data-qa.md).
