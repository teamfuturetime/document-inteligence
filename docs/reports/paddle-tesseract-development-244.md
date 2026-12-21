# Paired OCR development comparison — #244 (partial)

Paired native inference on HD04, HD09 and HD10 used the same manifest hashes,
preprocessing configuration and extraction rules. Both receipts were saved
before reading the verified expected JSON. The comparison uses exact canonical
normalized values from the five Local fields. All other expected invoice v2
fields are outside this comparison.

| Field | Paddle correct/missing/wrong | Tesseract correct/missing/wrong |
| --- | --- | --- |
| Invoice number | 3/0/0 | 0/0/3 |
| Invoice date | 0/3/0 | 0/3/0 |
| Seller name | 0/3/0 | 3/0/0 |
| Total amount | 0/3/0 | 0/3/0 |
| Currency | 0/3/0 | 3/0/0 |
| Total | 3/12/0 | 6/6/3 |

Denominator is 15 fields from three paired images, with seven missing sample
IDs retained. Paddle had better invoice number recognition; Tesseract found
seller and currency more often. Both abstained on dates and totals. These
figures are descriptive development comparisons, not independent accuracy.
Field labels are not full-page transcripts; CER is not computed.

Reproduce the Paddle receipt with the #243 runner, then run
`uv run --project backend --locked python scripts/run_paddle_samples.py --engine tesseract --output runtime/paddle-cpu/issue244-tesseract.json`.
After locking both receipts, run
`uv run --project backend --locked python scripts/compare_paddle_samples.py --paddle runtime/paddle-cpu/issue243-samples.json --tesseract runtime/paddle-cpu/issue244-tesseract.json --output runtime/paddle-cpu/issue244-comparison.json`.

The comparison validates paired input/config/rule hashes and expected file
checksums. The raw receipts and comparison stay outside Git. Full sample
coverage, manual disagreements and page-level transcripts are pending.

## Revalidated paired result

The same three images were rerun natively at clean source `08a561b2`
before opening expected labels. The strengthened comparator verifies unique
HD01–HD10 receipt IDs, dataset/manifest and engine identities, matching
image hashes, source frame, preprocessing and rule hashes, labels and field
types. It records unpaired IDs, denominator and per-image disagreements.

Results remain Paddle 3 correct / 12 missing and Tesseract 6 correct /
6 missing / 3 wrong across 15 paired field instances. No full page
transcripts were available. The receipt retains all seven missing IDs.
First native pair hashes:
- Paddle `25e38fbe56e191c9c07fa958563589374634ad5a8b7f1aca59e4ada799c207a1`.
- Tesseract `287811200c815ca46f89bebf96bb09b11546c1d9e820bc865dda177d02cc6d8d`.
- Comparison `173b1b5df2b9e086635fd9de245e9db2adbdf2c87e28d49b02c191611fe7571a`.

Tests include missing/duplicate IDs, wrong model or input identity,
configuration mismatch, label identity, duplicate predictions, invalid value
types, missing/absent labels, denominator and disagreement accounting.

## Review R275-01: value-level disagreements

The comparison now records the list of fields whose normalized predictions
differ, independently of their accuracy classifications. This retains
both-wrong and both-false-positive cases for manual review even when their
outcome labels agree. Equal wrong values and equal null values do not create
a value disagreement; null differs from zero. The existing field metrics
and paired denominator retain their definitions.

Six controlled-receipt regressions exercise these cases through the
production comparator. Recomputing the saved native paired receipts gives
the same 3/15 and 6/15 correct fields, the same three-image coverage and
nine disagreements before and after the fix. No OCR or model quality
measurement was run for this review correction.

Corrected comparison receipt SHA-256
`86af0b11f797459fd8d9a258e2f58a7d5e3554b0f1a09fe8ae1660a2fb8332f3`.
