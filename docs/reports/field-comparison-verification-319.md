# Frozen five-field comparison verification — #319

The verifier independently reconstructs the comparison using the existing
canonical field comparator, the two native prediction receipts, and the
manifest-verified synthetic labels. It checks receipt bytes, source inventory,
native status and coverage, every outcome, raw-value disagreements and
aggregate counts. A forged outcome with recomputed aggregates is rejected.

Run from this checkout with the original local receipt paths:

```powershell
uv run --project backend --locked python scripts/verify_field_comparison.py --paddle runtime/paddle-cpu/issue245-performance-revalidated/paddleocr-0.json --tesseract runtime/paddle-cpu/issue245-performance-revalidated/tesseract-0.json --comparison runtime/paddle-cpu/issue244-review-corrected-comparison.json --output runtime/field-audit-319.json
```

The original verified Windows receipts reproduced 3/10 paired samples, 15
field instances and 9 disagreements. Paddle: 3 correct, 12 missing.
Tesseract: 6 correct, 3 wrong, 6 missing. The aggregate local output SHA-256 is
6fb8180c7ee35ff4269ac1ea2ca07a2dd9e8fae5a7d9ac30994f2d3307d3dc36.
The seven unavailable images are included as unpaired. This verification is
post-inference development evidence. The controlled regression constructs
receipts from labels strictly inside the test, without invoking OCR; this
is not an independent inference or a benchmark. The raw receipt files remain
outside Git. No defaults, extraction rules or dataset labels were changed.
