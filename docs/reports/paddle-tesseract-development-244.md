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

## Selected-region character comparison and manual diagnosis

The transcript supplement from #243 contains 23 visually transcribed
single-line regions from HD04/09/10, with source image and transcript hashes.
It was created after the original development inference and is pending
independent reviewer verification. This is a selected-region diagnostic,
not full-page CER or a new independent sample set.

For each engine, take only intact source tokens fully contained in the
annotated rectangle, sort left-to-right, and normalize NFC and whitespace.
A span crossing a region boundary makes the pair ambiguous; no span is
split. An empty matched region counts as deletions. Aggregate CER is
(S + D + I) / reference characters; accent-only substitutions are diagonal
edit operations with the same case-sensitive base letter after stripping
combining marks and mapping đ/Đ to d/D. This does not count every omitted
accent-bearing character as an accent substitution.

| Image | Paired regions | Reference characters | Paddle edits | Tesseract edits |
| --- | ---: | ---: | ---: | ---: |
| HD04 | 7 | 128 | 11 | 7 |
| HD09 | 7 | 130 | 10 | 5 |
| HD10 | 9 | 141 | 13 | 7 |
| Total | 23 | 399 | 34 | 19 |

All 23 regions matched in both engines; no ambiguity or missing OCR spans.

| Engine | Substitutions | Deletions | Insertions | Accent-only substitutions | CER |
| --- | ---: | ---: | ---: | ---: | ---: |
| PaddleOCR | 13 | 21 | 0 | 13 | 8.52% |
| Tesseract | 19 | 0 | 0 | 16 | 4.76% |

Manual comparison against the source and frozen predictions:

- Both engines recognized the three invoice numbers within their source
  region. Tesseract's shared extraction included the adjacent date in
  invoice_number on every image (for example, 00004 followed by Ngày).
  Paddle line separation retained the number and produced 3/3 correct
  invoice-number fields.
- Tesseract returned the seller text with all required accents; Paddle
  dropped letters in "Đơn vị" and "Cửa", and changed the accent in "Mẫu".
  Shared extraction abstained on Paddle seller_name.
- Both engines recognized the date text in its isolated source region,
  yet both extracted invoice_date as null. The displayed label is the
  generic "Ngày"; the field rule did not yield a supported candidate.
- Both returned the total digits and currency in the selected source line,
  but the total label lost diacritics ("TNG" or "TONG"). Both total_amount
  predictions remained null. Tesseract obtained currency on 3/3, Paddle
  abstained. HD10's two item codes and row regions were preserved for
  diagnosis; no line-item extraction accuracy is claimed.
- For product names, Paddle recognized "Táo đ" and "Sa tươi"/"Sa tưoi",
  while Tesseract recognized the displayed "Táo đỏ"/"Sữa tươi".

These observations explain the distinction between region recognition and
the existing five-field extraction metrics. No extraction rules or defaults
were tuned using these examples.

Reproduce with
`uv run --project backend --locked python scripts/evaluate_paddle_regions.py --paddle runtime/paddle-cpu/issue245-performance-revalidated/paddleocr-0.json --tesseract runtime/paddle-cpu/issue245-performance-revalidated/tesseract-0.json --output runtime/paddle-regions-244-report-final.json`.
The raw diagnostic stays outside Git. Transcript manifest SHA-256
`f6c35f1fe3d75e42ee6d33e5829abe4448c3a6bafd5e3860a015387f04d4afc4`;
diagnostic report SHA-256
`3e29eb7b44815f24602925f8c0f08a26e20a8f923fc5c69ca3dcad0496d948a7`.
The saved native receipts are the original pair from the prior validated
development run. Seven intended images remain unavailable.

## Expanded reviewer diagnostic

The evaluator revalidated both frozen native receipts using bounded JSON
decoding, unique token identities and finite source-frame coordinates.
The expanded report includes per-image CER and explicit unavailable-region
counts, plus region identifiers and edit distances for paired disagreements.
The unchanged source annotations and native receipts reproduce the previous
aggregate: 23 paired regions, 399 reference characters, 34 Paddle edits
and 19 Tesseract edits. The region comparison identifies two lower-edit
Paddle regions, nine lower-edit Tesseract regions and twelve ties with zero
ambiguous pairs. The output is a development diagnostic restricted to
the three available images and selected regions.

The new local report is runtime/paddle-regions-244-expanded-review.json,
SHA-256 8c88dcec72ac62d66eef99489b8fc6dc8d0cc39b0710ed085e8d6220feb2e8cb.
Use the reproduction command above with a new output path to inspect
the by_sample and paired_outcomes sections. All 11 targeted region-metric
tests and 10 transcript tests passed.
