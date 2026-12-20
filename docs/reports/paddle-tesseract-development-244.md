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
