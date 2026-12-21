# Native Paddle backend workflow — #246

Native testing on Windows with the pinned optional CPU profile used the
synthetic HD09 PNG and two conversions of that same source, JPEG and single-page
PDF. These conversions are format integration cases, not additional accuracy
samples. The backend uses its actual worker and temporary SQLite runtime.

| Input | Native inference | Evidence spans | Review/null/confirm/export |
| --- | --- | ---: | --- |
| PNG | Passed | 23 | Passed |
| JPEG | Passed | 23 | Passed |
| Single-page PDF | Passed | 25 | Passed |

The verifier asserts source-bounded boxes and field-to-span IDs, five fields,
selected engine provenance and line granularity. It explicitly reviews the
visible five values, clears seller_name using reviewed_value=null, verifies
persistent null and rejection of confirmation, restores the reviewed value,
confirms the correct revision and exports exact reviewed data. The reviewed
values are not model-quality evidence.

Native Tesseract history remains unchanged when opened after Paddle startup.
The unmodified Tesseract native product verifier passed 26 checks with session
auth. Ninety targeted tests passed (pipeline, readiness, local OCR, Paddle
fault paths and Gemini config/mock tests). Missing interpreter/assets and
a simulated runtime model failure reject or fail the run with an explicit
code, preserving route metadata and without invoking Google or another OCR.

Reproduce with the pinned runtime and configured Tesseract executable:
- `uv run --project backend --locked python scripts/verify_paddle_backend.py`
- `uv run --project backend --locked python scripts/verify_paddle_history.py`
- `uv run --project backend --locked python scripts/verify_product.py --auth-mode session --output runtime/verify-246-tesseract.json`

Ruff check/format passed. Full backend CI and independent review remain
pending after the #242 dependency is integrated.
