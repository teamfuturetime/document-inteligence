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


def verify_paddle_assets(runtime: PaddleRuntime) -> dict:
    """Check engine files on disk before accepting a local request."""
    from document_pipeline.errors import PipelineError
    from document_pipeline.paddle_assets import (
        PaddleAssetError,
        read_model_manifest,
        verify_model_files,
    )

    if not runtime.python.is_file() or not runtime.worker.is_file():
        raise PipelineError("PROVIDER_UNAVAILABLE", "Thiếu môi trường PaddleOCR CPU.")
    try:
        return verify_model_files(runtime.models, read_model_manifest(runtime.manifest))
    except (PaddleAssetError, KeyError, OSError, ValueError) as error:
        raise PipelineError("PADDLE_MODEL_UNAVAILABLE", "Model PaddleOCR không hợp lệ.") from error
