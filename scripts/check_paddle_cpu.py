"""Check the optional Paddle CPU environment without downloading models."""

import argparse
import os
import subprocess
from pathlib import Path

from docintel.config import ROOT
from document_pipeline.paddle_assets import (
    PaddleAssetError,
    read_model_manifest,
    verify_model_files,
)


def main() -> None:
    default_python = (
        ROOT
        / "runtime/paddle-cpu/.venv"
        / ("Scripts/python.exe" if os.name == "nt" else "bin/python")
    )
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--python", type=Path, default=default_python)
    parser.add_argument("--root", type=Path, default=ROOT / "runtime/paddle-cpu/models")
    args = parser.parse_args()
    if not args.python.is_file():
        parser.exit(
            1,
            "Missing optional Paddle CPU interpreter; prepare the locked environment\n",
        )
    try:
        models = verify_model_files(
            args.root, read_model_manifest(ROOT / "pipeline/paddle/models.json")
        )
        result = subprocess.run(
            [
                str(args.python.resolve()),
                str(ROOT / "pipeline/paddle/probe.py"),
                "--det",
                str(models["det"].resolve()),
                "--rec",
                str(models["rec"].resolve()),
            ],
            timeout=60,
            check=False,
        )
    except (PaddleAssetError, OSError, subprocess.TimeoutExpired) as error:
        parser.exit(1, f"Paddle CPU environment check failed: {error}\n")
    if result.returncode:
        parser.exit(1, "Paddle CPU initialization failed; check the diagnostic above\n")


if __name__ == "__main__":
    main()
