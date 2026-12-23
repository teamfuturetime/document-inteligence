# Automated OCR evidence acceptance — #333

Run from a checkout containing the frozen synthetic dataset and annotation
manifest:

```powershell
uv run --project backend --locked python scripts/verify_ocr_acceptance.py --packet runtime/paddle-review-247.zip --legacy --output runtime/ocr-acceptance-333.json
```

The command validates the nine-member packet, replays the decision verifier,
reconstructs field and selected-region reports using the same immutable byte
snapshot, and cross-checks receipt hashes, coverage, metrics, and performance
denominators. It writes a new receipt. Add --require-complete to receive exit
2 when acceptance gates remain pending (exit 0 verifies evidence only).
Verification or malformed-input failures are nonzero and do not publish a
new result.

Actual replay of the original Windows packet returned evidence_verified=true
and acceptance_complete=false. Coverage remains three of ten images; the
independent native reproduction and owner decision gates are pending. The
strict command returned exit 2. Aggregate result SHA-256:
b8cfbc7daa6eaa1f65ba72137e1afbec71bc12fcbc2eec9465c8ccca8ae447cd.
No OCR inference, defaults or production contracts changed.
