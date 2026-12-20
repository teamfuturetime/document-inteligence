"""Optional local Paddle runtime paths without importing its Python packages."""

import os

from document_pipeline.paddle import PaddleRuntime

from docintel.config import ROOT


def paddle_runtime() -> PaddleRuntime:
    root = ROOT / "runtime/paddle-cpu"
    return PaddleRuntime(
        root / ".venv" / ("Scripts/python.exe" if os.name == "nt" else "bin/python"),
        ROOT / "pipeline/paddle/recognize.py",
        root / "models",
        ROOT / "pipeline/paddle/models.json",
    )
