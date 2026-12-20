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
