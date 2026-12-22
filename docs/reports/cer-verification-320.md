# Frozen source-region CER verification — #320

Reconstruct each selected region from the original native token geometry and
manifest-verified source annotations. Compare reported references, frames,
token identities, normalized text, missing/ambiguous status, edit counts,
global and per-image summaries, and paired outcomes. An independent
linear-space Levenshtein distance oracle cross-checks the edit distance.
The oracle is bounded to 4096 characters per side and one million character
pairs. The preflight checks text before running canonical edit reconstruction.

Run against the original local native pair and expanded diagnostic:

```powershell
uv run --project backend --locked python scripts/verify_region_comparison.py --paddle runtime/paddle-cpu/issue245-performance-revalidated/paddleocr-0.json --tesseract runtime/paddle-cpu/issue245-performance-revalidated/tesseract-0.json --regions runtime/paddle-regions-244-expanded-review.json --output runtime/cer-audit-320-expanded.json
```

For the original report layout use the original diagnostic file
paddle-regions-244-report-final.json and explicitly pass --legacy.
The legacy audit reconstructs per-image and outcome information, which was
absent in the old report. Expanded mode requires both sections.

| Metric | PaddleOCR | Tesseract |
| --- | ---: | ---: |
| Reference characters | 399 | 399 |
| Edit distance | 34 | 19 |
| CER | 8.52% | 4.76% |
| Accent-only substitutions | 13 | 16 |

Both frozen reports verified 23 paired regions, zero ambiguous regions and
three images. Paddle has two lower-edit regions, Tesseract nine, and twelve
ties. The 320 verification receipts have SHA-256:

- Expanded: e896a2dd8349a242ac0fd6e4a2f13c6792efd7d78b4b61eaff804e4f28dc89ab.
- Legacy: 5dd85df6a7a5ee3ddc892e1d6a1397ba5d85577e8c35b2e9b0244c372668f271.

The controlled tests checked 1600 short word pairs, including Vietnamese
accent variants, and rejected a report whose recognized text and all
dependent summaries were modified consistently. Raw runtime records are
local. This is retrospective development evidence for selected source regions;
the seven unavailable images and independent native reproduction remain
pending under #243/#247. No extraction or OCR default changed.
