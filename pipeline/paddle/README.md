# Optional Paddle CPU environment (#239)

Windows x86-64 / CPython 3.12. The backend remains on its existing Python 3.14 lock. This profile is only for the local experiment in [#237](https://github.com/teamfuturetime/document-inteligence/issues/237). Model selection and limitations are documented in [#238](https://github.com/teamfuturetime/document-inteligence/issues/238). Do not install Paddle in the backend venv.

## Reproduce setup and verify offline

From the repository root in PowerShell:

```powershell
uv venv --python 3.12 runtime/paddle-cpu/.venv
uv pip sync --python runtime/paddle-cpu/.venv/Scripts/python.exe --require-hashes --only-binary :all: pipeline/paddle/requirements-windows-x64.lock
uv run --project backend --locked python scripts/prepare_paddle_models.py --download
uv run --project backend --locked python scripts/prepare_paddle_models.py
uv run --project backend --locked python scripts/check_paddle_cpu.py
```

The first two setup commands use the package index. Only `--download` fetches missing model files at immutable revisions; every file must match `models.json` before publication. The last two commands do not need a network and never fetch missing assets. If an existing file fails its hash, isolate the corrupted file and explicitly prepare it again; do not accept an unverified checkpoint. The probe checks the separate interpreter, exact Paddle versions, model hashes, and initializes the two models with a Python socket audit guard and four CPU threads. It disables extra orientation/unwarp modules and the host connectivity check. No document inference is performed by this probe.

The checked-in lock is Windows x64/CPython 3.12 specific. To update it deliberately, run `uv pip compile pipeline/paddle/requirements.in --python-version 3.12 --python-platform x86_64-pc-windows-msvc --generate-hashes --only-binary :all: --output-file pipeline/paddle/requirements-windows-x64.lock --no-header`, review versions and rerun native setup. Linux has not been exercised for this profile. Model files, venv and caches belong under `runtime/`, outside Git. Tesseract still runs via the normal backend; no new production provider option is added by this issue.

## Select the experimental Local engine (#242)

After preparing and verifying the pinned runtime above, stop the app and set
`DOCINTEL_PROVIDER_MODE=paddleocr` in the local environment before startup.
The original `tesseract`, `unconfigured` and `fixture` modes retain their values.
No Paddle packages are imported into the backend interpreter.

The backend readiness snapshot runs the guarded native initialization probe.
Capabilities and readiness report `provider_mode=paddleocr`; invoice v1 is the
supported Local OCR schema in this profile. Existing review/history remains
readable. Local application OCR requires returning to the Tesseract profile.
Queued work records the selected engine, and a restart with a different engine
fails the pending run with LOCAL_ENGINE_CHANGED rather than substituting OCR.
Existing completed run metadata is preserved.

Missing interpreter/models and native failures are surfaced through explicit
error codes. Fix the optional setup and restart before submitting another run.
The production default stays unchanged. To roll back, stop the app and restore
`DOCINTEL_PROVIDER_MODE=tesseract`; use the normal Tesseract runtime configuration.

The new opt-in readiness enum requires clients to accept the additional value.
Current Android BackendProbe strictly accepts the previous enum; Android
compatibility for the opt-in profile needs its owner's approval and separate
work. No Android or Web UI changes are included in this issue.

Native smoke: `uv run --project backend --locked python scripts/verify_paddle_local.py`.
It executes real HD09 recognition through backend admission and a queued run,
then verifies persisted engine provenance after restarting in Tesseract mode.
This smoke passed on the local Windows CPU runtime; the full document workflow
and media formats are covered separately by #246.
