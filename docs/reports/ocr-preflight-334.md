# CPU OCR reproduction preflight — #334

From a clean checkout, with the optional CPU environment and pinned models
prepared as described in the Paddle CPU setup runbook, run:

```powershell
uv run --project backend --locked python scripts/verify_ocr_preflight.py --output runtime/ocr-preflight-334.json
```

Use --python, --models, --tessdata and --tesseract for existing separate
local runtimes. The preflight records Git identity/cleanliness, host, verified
sample inventory, pinned model/lock identity, Tesseract version/languages
and the existing native Paddle CPU initialization probe. It reports missing
or corrupt artifacts and timeout without downloading or falling back.
The clean source and all seven checks must pass for readiness. Full sample
coverage is reported separately; readiness is not acceptance or an accuracy
result.

Actual Windows run on clean source f6323a23 with the existing locked CPU
environment passed 7/7 checks. The Paddle native probe initialized CPU with
four threads (PaddlePaddle 3.3.1, PaddleOCR/PaddleX 3.6.0); Tesseract
v5.4.0.20240606 listed vie and eng. All model hashes verified.
The original 3/10 synthetic coverage is explicit. The first run correctly
reported missing Tesseract on PATH, then the implementation was corrected
to honor the product executable setting and Windows version format.
Verified local receipt SHA-256:
0b36a70eeaa547fe6f3a04770d0fc4b1f2d897ae713648126b859af9fb895aa9.
No inference, data download or provider/default change occurred.
