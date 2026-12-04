# Synthetic native upload fixture

`synthetic-invoice.png` is an unchanged copy of repository input
`data/product/images/hoa_don_007.png` (synthetic development sample, manifest verified).
SHA256: `e3aedcd764f7466491623de17437031ecc532a67e0fea2f009a30fadd7898969`.

Packaged only in the instrumented test APK. A test-only ContentProvider exposes its
encoded bytes as a content URI to exercise the real selected-input/upload path.
The backend uses canonical preprocessing/Tesseract/extraction; no gold annotation is
sent to inference. Native assertions verify workflow/type/hash/owner/idempotency and
model execution, not OCR accuracy, quality acceptance or a benchmark.

Correction: the first native workflow run used `hoa_don_000`, which the manifest
assigns to test. Its earlier development label was wrong. No annotation, accuracy
metric, candidate selection or inference-rule change used that run; retain it as
workflow-only history, never an independent holdout measurement. The active asset
is now development-only and a repository test verifies split/source/hash together.
