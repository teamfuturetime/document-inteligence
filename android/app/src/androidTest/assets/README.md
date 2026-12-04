# Synthetic native upload fixture

`synthetic-invoice.png` is an unchanged copy of repository input
`data/product/images/hoa_don_000.png` (synthetic development sample).
SHA256: `fe2c356f573d6dae452f108f2ce73181242b8ccbe348c0f3d4667d2c02607b68`.

Packaged only in the instrumented test APK. A test-only ContentProvider exposes its
encoded bytes as a content URI to exercise the real selected-input/upload path.
The backend uses canonical preprocessing/Tesseract/extraction; no gold annotation is
sent to inference. Native assertions verify workflow/type/hash/owner/idempotency and
model execution, not OCR accuracy, quality acceptance or a benchmark.
