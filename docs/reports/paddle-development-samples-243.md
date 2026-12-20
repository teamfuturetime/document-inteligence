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
