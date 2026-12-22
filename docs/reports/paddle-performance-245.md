# CPU resources on development samples — #245 (partial)

Windows 11 Pro build 26200, Intel i7-11850H (8 cores, 16 logical), 16,886,083,584
bytes RAM. Measurement sampled process-tree RSS and cumulative CPU every 50 ms
via psutil 7.2.2 from the pinned Paddle environment. Both engines ran the same
three verified synthetic images sequentially, with an initial round and three
repeat rounds (all eight receipts inferred all three available inputs).
Paddle worker uses four CPU threads. The machine was a normal workstation;
OS caches were not explicitly flushed.

| Engine | Initial elapsed (s) | Mean repeat elapsed (s) | Mean sampled CPU (s) | Peak repeat tree RSS (MiB) |
| --- | ---: | ---: | ---: | ---: |
| Tesseract | 3.797 | 3.661 | 2.797 | 95.58 |
| PaddleOCR | 40.344 | 38.625 | 103.526 | 709.86 |

Each elapsed observation covers the three-image runner including process and
model initialization. The current adapters launch a process for each page,
so repeat rounds reflect host caching; persistent warm-model inference is
not measured. CPU and RSS are sampled lower bounds, not exact accounting of
short-lived descendants. Paddle model artifacts occupy 13,114,061 bytes;
its optional Python environment occupies 770,614,620 bytes; Tesseract model
artifacts occupy 4,644,363 bytes. These measures describe this machine only.

Run from the repo root with the pinned environments and Tesseract executable
configured: `runtime/paddle-cpu/.venv/Scripts/python.exe scripts/measure_paddle_performance.py --output runtime/paddle-cpu/issue245-performance`.
All eight receipts plus performance.json remain in ignored runtime storage.
Seven intended images are still unavailable, so the ten-image acceptance
remains incomplete.

The local Tesseract distribution at the configured executable's directory
occupied 75,658,744 bytes (recursive file sizes, excluding separately
configured tessdata directory). Performance receipt SHA-256:
`07539c647dc068ba378c9f03c5be3b047124e05e9f33dacfa1abdfaeb2e48819`.

## Second measurement with validated round receipts

Clean source `08a561b2`, same Windows CPU and three synthetic images.
The runner now guards deadlines, verifies receipt hashes, binds engine and
model/config/rules identity, checks comparable inputs and statuses, and
excludes invalid measurements from the paired summary.

| Engine | Initial seconds | Mean 3 repeat seconds | Mean sampled CPU seconds | Peak repeat RSS bytes |
| --- | ---: | ---: | ---: | ---: |
| Tesseract | 4.422 | 3.297 | 2.391 | 104747008 |
| PaddleOCR | 47.047 | 37.490 | 100.781 | 744837120 |

All four pairs were valid (three repeats and the first round), with zero
rejected pairs and three images per round. The full benchmark flag remains
false because seven intended inputs are missing. CPU and RAM are sampled,
not exact accounting; no persistent warm model or Linux runs were measured.

Performance report SHA-256
`0f578c0004e1ce52fa5e3c2a36241b9b35fbc78bb9fbded9caa56cb8d6430886`.
Reproduce using the command above with a new output directory.

## Supplemental model initialization and post-initialization timing

The experimental profiler prepares HD04/09/10 once with the default
PipelineConfig, then gives both engines the exact same verified prepared
PNG bytes. It runs one first pass and three repeated passes (12 observations
per engine). The Paddle subprocess initializes the pinned model once,
reuses it during the experiment and separately measures decode and
recognition/serialization. The product worker is unchanged and continues
initializing per request. Tesseract's CLI control does not retain a model:
the probe is measured separately and each request includes its own model
loading and CLI invocation. The two phase timings are diagnostic and should
not be treated as equally warm engine timings.

Windows 11 Pro, Intel i7-11850H, same local machine and runtime as prior
resource reports. PaddlePaddle 3.3.1, PaddleOCR 3.6.0, PaddleX 3.6.0 (4 CPU
threads), Tesseract 5.5.0.20241111 (OMP_THREAD_LIMIT=1).

| Phase | Paddle wall seconds | Tesseract wall seconds |
| --- | ---: | ---: |
| Model initialization (Paddle) / probe (Tesseract) | 11.187 | 0.567 |
| First-pass mean recognition / full CLI request per image | 7.749 | 0.500 |
| Repeat mean recognition / full CLI request per image | 7.156 | 0.531 |
| Repeat mean decode per image (Paddle only) | 0.005 | — |

Paddle initialization process CPU was 3.875 seconds; repeat recognition CPU
mean 28.844 seconds per image, which includes native threads. Process CPU
of a Tesseract child is not derived from backend CPU clocks. Peak memory
and full process-tree CPU are reported in the separate #245 production-style
resource benchmark above. All 12 observations per engine were present and
hash-matched across four passes; seven intended images remain missing.

Reproduce:
`uv run --project backend --locked python scripts/profile_ocr_phases.py --output runtime/issue245-phase-profile`
with the optional pinned CPU setup and configured Tesseract executable.
All prepared PNGs and raw receipt stay ignored. Source commit
`16a951e9dfe0d3ff2d03da98a48153527e8f20fa` was clean during the run.
Receipt SHA-256 `657561573a2b5d0dcd1d7ebb1a9fa9e0018edaa3b1c28e582d3e6bce1c22ab87`.
Eight phase tests passed, including input hash alteration, timeout,
missing/duplicate observations and phase aggregation. No model accuracy
claim or persistent product adapter change is made.
