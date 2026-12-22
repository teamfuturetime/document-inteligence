# PaddleOCR Local experiment — #247 interim decision report

## Decision status

Recommend retaining Tesseract as the default Local engine and treating PaddleOCR
as a manually selected invoice-only experiment. This recommendation is based on
the available native development evidence and the greater observed CPU/RAM/startup
cost. It requires team review and does not authorize a production change.

## Evidence inventory

| Issue | Evidence |
| --- | --- |
| #238–239 | PR #258/#259, merged: model selection, pinned CPU runtime and offline setup |
| #240–241 | PR #264/#265: raw recognition, source geometry, five-field evidence |
| #242 | PR #266: startup configuration, fail-closed routing and historical run provenance |
| #243 | PR #267: three verified synthetic samples; seven missing |
| #244 | PR #268: paired native development comparison |
| #245 | PR #270: initial and three repeated resource observations per engine |

The available set consists of HD04, HD09 and HD10, with manifest hashes in
`data/gemini-invoices/manifest.json`. HD01–03 and HD05–08 remain unavailable
after searching remote refs and reachable history. The paired scores use 15
field instances, three samples × five Local fields. There is no full-page
verified transcription, so page CER and accent-error rate are not computed.

| Field | Paddle correct / missing / wrong | Tesseract correct / missing / wrong |
| --- | --- | --- |
| Invoice number | 3 / 0 / 0 | 0 / 0 / 3 |
| Date | 0 / 3 / 0 | 0 / 3 / 0 |
| Seller | 0 / 3 / 0 | 3 / 0 / 0 |
| Total | 0 / 3 / 0 | 0 / 3 / 0 |
| Currency | 0 / 3 / 0 | 3 / 0 / 0 |
| Overall | 3 / 12 / 0 | 6 / 6 / 3 |

Paddle's Latin recognizer misses Vietnamese diacritics in several printed labels,
which can cause conservative extraction to abstain. The shared extraction rules
were not tuned on these sample results. Both engine outputs are development
evidence, not an independent quality claim.

| Resource (three-image repeat mean) | PaddleOCR | Tesseract |
| --- | ---: | ---: |
| Wall time (seconds) | 38.625 | 3.661 |
| Sampled CPU (seconds) | 103.526 | 2.797 |
| Peak sampled process-tree RSS (MiB) | 709.86 | 95.58 |
| Models (bytes) | 13,114,061 | 4,644,363 |

Windows 11 Pro / Intel i7-11850H / 16 GB RAM only. The optional Paddle venv
occupies 770,614,620 bytes and Tesseract distribution 75,658,744 bytes.
Each native inference launches the respective engine; no persistent warm
Paddle model was measured. Sampling can miss short-lived processes.

## Operation and boundaries

Follow the CPU setup in PR #259 and the startup selection instructions
in PR #266. Use the explicit Paddle profile only for synthetic/sample invoices;
verify readiness, model hashes and run provenance. Switch back to Tesseract at
startup after stopping the app. The current Android strict readiness parser
requires an owner-approved compatibility update before using the opt-in profile.

Use pinned model artifacts and their recorded upstream licensing provenance
from #238. Avoid real identity documents, unapproved external services, secrets
in Git or transferring metrics across document schemas. Run the same evidence
checks with independent representative layouts before claiming a quality gain.

Completion requires the remaining seven authorized images, full paired
comparison, full performance coverage, #246 integration evidence and an
independent reviewer rerun. Do not close #82–#85 or claim the experiment has
been accepted while these gates remain open.

## Integration evidence and reviewer reproduction

[PR #271](https://github.com/teamfuturetime/document-inteligence/pull/271)
contains 10 commits and native PNG/JPEG/single-page PDF results with
23/23/25 source spans. The persisted explicit-null review, validation,
confirmation, JSON export, stale CAS and preview dimensions passed.
A genuine historical Tesseract run was readable after selecting Paddle.
The existing Tesseract native verification passed 26 checks; 90 targeted
tests and the three latest fault tests also passed. The media conversions
derive from HD09 and are not independent accuracy examples.

Reviewer task after the related PRs integrate: prepare the locked CPU
environment, run
`uv run --project backend --locked python scripts/verify_paddle_evidence.py --output runtime/paddle-cpu/reviewer-hd09.json`
and record the Git SHA, observed source frame, evidence count, field
abstentions and receipt SHA-256 on #247. Separately run the existing product
verifier on Tesseract. The reviewer result has not yet been supplied.

Receipt sources:
- [#267 native sample receipt](https://github.com/teamfuturetime/document-inteligence/pull/267):
  SHA-256 `278651d60785005980e346f4cbe5640647c48ff167c8f09ed5d6f95c7c09aedc`.
- [#268 comparison](https://github.com/teamfuturetime/document-inteligence/pull/268):
  SHA-256 `d96983a73025cefdb4c90579e70352f4164b9f847e672b9f12e02afb46a361f3`.
- [#270 performance](https://github.com/teamfuturetime/document-inteligence/pull/270):
  SHA-256 `07539c647dc068ba378c9f03c5be3b047124e05e9f33dacfa1abdfaeb2e48819`.

Full ten-sample acceptance and reviewer reproduction remain outstanding.

## Latest audited evidence packet

The post-inference verifier in scripts/verify_paddle_decision.py checked nine
receipt files using their SHA-256 hashes, exact paired input identity, source
manifest linkage and recomputed comparison, resource, region and phase summaries.
The aggregate receipt (local runtime/paddle-decision-247-verified-v2.json)
has SHA-256
47522cd2ea08bbb6c9f962cc682957ee2b5173041d797dd93bb7a3500bb3adf9.
It contains no raw recognition text.

| Latest verified development measurement | PaddleOCR | Tesseract |
| --- | ---: | ---: |
| Correct of 15 field instances | 3 | 6 |
| Missing of 15 field instances | 12 | 6 |
| Region edit count / reference characters | 34/399 | 19/399 |
| Region CER (23 paired regions) | 8.52% | 4.76% |
| Accent-only substitutions | 13 | 16 |
| Three-image CLI repeat wall mean (s) | 37.490 | 3.297 |
| Sampled CPU mean (s) | 100.781 | 2.391 |
| Peak sampled process-tree RSS (bytes) | 744837120 | 104747008 |

All four resource rounds were valid. The separate persistent-model experiment
(#309) measured Paddle initialization at 11.187 s, first recognition mean at
7.749 s and repeated recognition mean at 7.156 s. The Tesseract CLI control
probe was 0.567 s and repeated request mean 0.531 s. Each engine contributed
12 recognition observations. The persistent model is experimental; the product
still launches an OCR subprocess per request.

The native Tesseract session regression receipt from source commit
6b916dd089ebe07c710b7f3934b1a86e3072f016 passed 26 checks.
The decision audit has 12 targeted tests. Reproduce the aggregate verifier
with the native Paddle/Tesseract receipts, corrected comparison, repeated
performance receipt, region report and transcript manifest (#306/#307),
phase report and prepared manifest (#309), and native workflow receipt.
Run the verifier with --help to see the required input paths and use a new
--output path. Raw runtime receipts remain local; the hashes establish which
receipts were audited and can be compared during an independent rerun.

Coverage remains three of ten source images. HD01, HD02, HD03, HD05, HD06,
HD07 and HD08 are unavailable. Region CER applies only to the annotated
regions of the development cohort. The recommendation remains Tesseract
default with Paddle opt-in, pending the remaining authorized samples,
independent reviewer reproduction and owner decision.

## Portable reviewer handoff

The exact nine receipts can be transferred as one local ZIP, with a deterministic
manifest of role, filename, length and SHA-256. The package creation command
runs the existing decision verifier on a byte snapshot before publishing the
archive. The review command reads fixed members, rejects duplicates or
unexpected paths, verifies all hashes and runs the same decision verifier again.
No output archive is committed to Git.

Run `python scripts/paddle_review_packet.py create --help` through the locked
backend environment to see the nine role arguments. A reviewer with the ZIP
and checkout containing the versioned synthetic annotations can run:

```powershell
uv run --project backend --locked python scripts/paddle_review_packet.py verify --packet runtime/paddle-review-247.zip
```

A local package created from the original nine Windows receipts was verified
by both create and verify. ZIP length 20,939 bytes, SHA-256
65bad76bc1f93dbc6ecd60d8fb58a99df95eaa4dacf3b5a9969ba31a9bbcddc.
Both commands returned the original aggregate SHA-256
47522cd2ea08bbb6c9f962cc682957ee2b5173041d797dd93bb7a3500bb3adf9.
The eight packet tests cover exact roles, byte limits, deterministic packaging,
unexpected and duplicate archive entries, tampering, and failed verifier gating.
The archive is available locally for authorized reviewer handoff; the above
check replays existing receipts, whereas independent HD09 native inference
is a separate acceptance step. The authorized dataset still has only
HD04/09/10; the seven other IDs remain unresolved.
