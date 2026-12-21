# PaddleOCR source evidence — #241

## Native verification

Source sample HD09 is a synthetic invoice, verified against its manifest with SHA-256
`69d3042bf6b15ec315e7ba8198651be441dc8a54d0d2b1ddd83879ca7bd84892`.
The engine was PaddleOCR 3.6.0, PaddlePaddle 3.3.1 and PaddleX 3.6.0 running on local CPU.
No expected labels were read during inference.

| Scale | Source frame | Processed frame | Line spans | Non-null predictions | Elapsed seconds |
| --- | --- | --- | ---: | ---: | ---: |
| 1.0 | 1300 × 900 | 1300 × 900 | 23 | 1/5 | 20.0748 |
| 0.75 | 1300 × 900 | 975 × 675 | 23 | 1/5 | 15.0367 |

Both overlays were inspected against the original image: the heading, seller,
invoice number, date, table cells and totals have boxes over their respective
source text. The IDs follow the engine line sequence and are unique in each run.
Each box is positive and within the original image; recognized lines retain their
Unicode text and actual score. The invoice number `00009` links to
`paddle-line-3`. Date, seller, total and currency were null in both runs.
The recognizer drops some Vietnamese characters, and the shared conservative
extraction rules did not find supported evidence for those four fields.
No rules were tuned on HD09. These runs check evidence geometry and plumbing,
with recognition quality and configuration selection deferred to later issues.

The pipeline source SHA-256 was
`d43b27bf9918046768d53965a3e5d20e61cd891c58cedaa84ac204fcec58f59b`
for both runs. Git provenance recorded dirty worktrees at `6971a731` and
`c76ef085` respectively while the smoke script was being added/extended.

## Reproduction

- Prepare the separate CPU runtime and pinned models per [Paddle setup](../../pipeline/paddle/README.md).
- Run `uv run --project backend --locked python scripts/verify_paddle_evidence.py --output runtime/paddle-cpu/evidence-241-hd09.json`.
- Run the same command with `--scale 0.75 --output runtime/paddle-cpu/evidence-241-hd09-scaled.json`.
- The generated JSON and annotated PNG stay in ignored runtime storage. JSON hashes:
  - Default scale: `74d5c3af427da68e4a8eceeeb5f244835e490bd1639a74174dc3e144e645c743`.
  - Reduced scale: `ebd54f0c3ce6f17dc4748037c4c7a66b90df5b42ee015f0e06bb7fe5d79d1174`.

## Regression and scope

- Pipeline suite: 63 tests passed, including rotation/rescaling, invalid geometry,
  line IDs, empty results, null score, evidence links, the five shared extraction
  fields, failure propagation and the Tesseract default route.
- Native Tesseract product workflow: 26 checks passed with
  `uv run --project backend --locked python scripts/verify_product.py --auth-mode session --output runtime/verification/paddle-241-tesseract-regression.json`
  using the local Tesseract executable and Gemini disabled. Report SHA-256
  `059ccba5800133fd15adf74afc5ba640b6e5a8dc2f9cd120f9b7cedd02dc367d`.
- Ruff check/format, 29 generated contracts, data/fixture checks and repository check passed.
- Explicit internal Paddle runtime injection is limited to invoices. Public contracts,
  product provider selection, review state and Tesseract default behavior are preserved.
  The source evidence is line-level; no word-level boxes or scores are synthesized.
