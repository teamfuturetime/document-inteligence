# Native Paddle development samples — #243 (partial)

The verified corpus contains three synthetic files, HD04, HD09 and HD10.
A search of all remote refs after fetch/prune and reachable Git history found
no HD01–03 or HD05–08 image paths. The source manifest contains only three
image hashes. The missing IDs are retained in every receipt.

| ID | Status | Lines | Non-null fields | Seconds |
| --- | --- | ---: | ---: | ---: |
| HD01 | Missing | — | — | — |
| HD02 | Missing | — | — | — |
| HD03 | Missing | — | — | — |
| HD04 | Inferred | 21 | 1/5 | 10.9461 |
| HD05 | Missing | — | — | — |
| HD06 | Missing | — | — | — |
| HD07 | Missing | — | — | — |
| HD08 | Missing | — | — | — |
| HD09 | Inferred | 23 | 1/5 | 13.7385 |
| HD10 | Inferred | 29 | 1/5 | 13.3027 |

All three native outputs retained valid source bounds and field evidence links
when checked against the saved JSON. Only invoice_number was non-null on all
three. Model labels were not read during inference. These are observed
development results; there is no complete 10-image evaluation yet.

Run `uv run --project backend --locked python scripts/run_paddle_samples.py --output runtime/paddle-cpu/issue243-samples.json`
against the manifest-verified corpus. The command retains statuses for missing,
duplicate, altered and failed inputs. It records pipeline/version/model/config
provenance with each result. Raw output stays outside Git.

Receipt source commit `87023cb05f22e491ae37dda08fbb4436536238bf`, pipeline hash
`d9fc8118bc619a41e4ad3ab0c0e9c6dfb4901b045b1fc0664774d4baeb6b4e93`;
receipt SHA-256 `278651d60785005980e346f4cbe5640647c48ff167c8f09ed5d6f95c7c09aedc`.
Missing seven images require an authorized source, rights and hashes. Retain
the incomplete status until all ten distinct valid samples are executed.

## Revalidated receipts

At source commit `08a561b2e07df9bcd2d145f54e026397a720cf2c` (clean),
the strengthened runner was executed as part of the second performance
measurement. All HD04/09/10 inputs were inferred; all seven other requested
IDs remained explicitly missing. The current receipt binds the manifest,
actual engine, config and rules, exact five-field contract and evidence
links. Pipeline source SHA-256
`e592177e80e1654159d65f49478e2a426999fe2a5e4bd8319e339b76d098a04d`.
Initial Paddle receipt SHA-256
`25e38fbe56e191c9c07fa958563589374634ad5a8b7f1aca59e4ada799c207a1`.

Inventory and receipt regression tests cover invalid/duplicate manifest entries,
unregistered and oversized inputs, exact field identity, geometry/links,
fixture or wrong-engine results, failures, and partial coverage.

## Selected source-region transcripts

After the original development runs, visually transcribed selected single-line
regions directly from the three pinned synthetic PNGs, in their 1300×900
EXIF-normalized source frame. The independent transcript manifest records
the original image manifest SHA-256 plus per-transcript hashes. The 23 regions
cover the heading, seller, invoice number, date, item code/name and total;
HD10 includes both repeated item rows. Each transcript is an author-side
visual annotation pending independent reviewer verification. These regions
are a post-hoc supplement for diagnosis, not an independent test corpus or a
full-page transcript. They are read only by evaluation code after inference.

See `data/gemini-invoices/transcripts/manifest.json` and
`backend/src/docintel/evaluation/region_transcripts.py`. Run
`uv run --project backend --locked pytest backend/tests/test_region_transcripts.py -q`
to verify hashes, source bounds and altered transcript rejection.
The corpus remains three of ten original images. No missing ID was filled
by a variant or copy.

The coverage command
`uv run --project backend --locked python scripts/check_region_transcripts.py`
checks the authorized image inventory and transcript manifests without running
OCR. It reports HD01–HD10 explicitly, with 23 annotated regions across the
three verified images and zero regions for each missing image. Transcript
validation now rejects duplicate keys, unsafe paths, altered or unverified
images, over-budget input, missing provenance and noncanonical region IDs/text.
Ten targeted transcript tests passed.
