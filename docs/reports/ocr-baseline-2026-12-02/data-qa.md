# Current local baseline — data QA and frozen replay

Refs [#78](https://github.com/teamfuturetime/document-inteligence/issues/78).
Checks executed at clean source `8acac4b` (full SHA in
[data evidence](../../evidence/ocr-baseline-2026-12-02/data-qa.json)); no inference in this milestone.
Environment and predeclared measurement plan: [inventory](environment.md).

## Actual independent reruns

```powershell
uv run --project backend --locked python scripts/check_data.py
uv run --project backend --locked python scripts/audit_product_data.py --output ../data-audit.json
uv run --project backend --locked python scripts/check_evaluation_regression.py
```

The output path is relative to the isolated worktree; choose a new path on reproduction.
`check_data.py` and the replay script have no argparse help mode. The initial replay invocation
with `--help` also executed its read-only regression; the explicit command above was then run
and saved. Neither invocation performs native inference or selects a configuration.

| Check | Actual result |
|---|---|
| Fixture manifest | PASS — 6 contract fixtures; not OCR measurements |
| Product manifest / labels / images | PASS — 150 samples, 150 parents, hashes/types/statuses; no new visual geometry review |
| Splits | 90 development, 30 validation, 30 test; per type 45/15/15 |
| Field support (all labels, not accuracy) | 882 present, 10 absent, 8 unreadable; 900 fields |
| Parent separation / duplicate input / label checks | PASS through current manifest/data audit |
| Template limitation | Six template families shared across splits; no unseen-layout claim |
| Audit versus #5 evidence | Exact semantic equality; no dataset drift |
| Seven #5 frozen fingerprints | All match current bytes: manifest, generator, no-score config, rules, model lock, frozen report/predictions |
| Frozen evaluator replay | PASS — 30 recorded documents, `new_inference=false` |

Manifest SHA256: `3e5cf4c039b7c4f678ba3a5c3ac39a8b0aa7b921f9d1923b2040053f04d3ccdb`.
The [machine-readable reconciliation](../../evidence/ocr-baseline-2026-12-02/data-qa.json)
contains the complete audit, expected/actual fingerprints, replay counts and raw-log hashes.
Local originals live beside this worktree in `runtime/issue78-20261202/` of the user's checkout.

Frozen replay deliberately reads the **existing historical test artifact and corresponding
labels** to check evaluator regression. This is the explicitly authorized frozen replay,
not a new holdout run, test inspection for root-cause selection, or a current native baseline.
Its original engine is 5.4.0.20240606 and pipeline digest differs from today's inventory.
Historical replay scores are not evidence that current OCR achieved those scores.

## Human QA reconciliation

[#5](https://github.com/teamfuturetime/document-inteligence/issues/5) and
[PR #35](https://github.com/teamfuturetime/document-inteligence/pull/35) are completed sources,
not missing infrastructure to rebuild. The agent audit on 18/11 preceded the member's
[direct human confirmation](https://github.com/teamfuturetime/document-inteligence/issues/5#issuecomment-7002179423)
on 19/11: 18 PNGs, 108 fields, 104 present/2 absent/2 unreadable, 108 matches, no disagreements
within that sample. [Leader acceptance](https://github.com/teamfuturetime/document-inteligence/issues/5#issuecomment-7003477309)
closed #5. This task verifies those references and fingerprints; it does not perform or
claim new human image review. The dataset card/protocol entry point now reflects that fact.

The previous [audit report](../../data/baseline-review-2026-11-18.md) and evidence remain
unchanged historical snapshots. No gold, split, font/generator, image, model, pipeline config
or frozen report/prediction was changed. Sample QA is not approval of all 150 images/900
labels, real invoices, unseen layouts, handwriting or multi-page documents.
