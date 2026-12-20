"""Raw, line-level Paddle recognition result; no domain field mapping here."""

import os
import subprocess
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Annotated

from pydantic import Field

from document_pipeline.errors import PipelineError
from document_pipeline.models import Model, Score
from document_pipeline.paddle_assets import (
    PaddleAssetError,
    read_model_manifest,
    verify_model_files,
)
from document_pipeline.preprocessing import PreparedImage

Coordinate = Annotated[float, Field(allow_inf_nan=False)]
Point = tuple[Coordinate, Coordinate]


class PaddleLine(Model):
    text: str = Field(min_length=1)
    polygon: tuple[Point, Point, Point, Point]
    confidence: Score | None


class PaddleResult(Model):
    lines: tuple[PaddleLine, ...]
    versions: dict[str, str]


@dataclass(frozen=True)
class PaddleRuntime:
    python: Path
    worker: Path
    models: Path
    manifest: Path


def recognize_raw(page: PreparedImage, runtime: PaddleRuntime, timeout: float):
    started = time.monotonic()
    if not runtime.python.is_file() or not runtime.worker.is_file():
        raise PipelineError("PROVIDER_UNAVAILABLE", "Thiếu môi trường PaddleOCR CPU.")
    try:
        manifest = read_model_manifest(runtime.manifest)
        models = verify_model_files(runtime.models, manifest)
    except (PaddleAssetError, KeyError, OSError, ValueError) as error:
        raise PipelineError("PADDLE_MODEL_UNAVAILABLE", "Model PaddleOCR không hợp lệ.") from error
    remaining = timeout - (time.monotonic() - started)
    if remaining <= 0:
        raise PipelineError("PROCESSING_TIMEOUT", "OCR quá thời gian.")
    try:
        completed = subprocess.run(
            [
                str(runtime.python.resolve()),
                str(runtime.worker.resolve()),
                "--det",
                str(models["det"].resolve()),
                "--rec",
                str(models["rec"].resolve()),
            ],
            input=page.png,
            capture_output=True,
            timeout=remaining,
            check=False,
            env={
                key: value
                for key, value in os.environ.items()
                if not key.upper().startswith("DOCINTEL_")
            },
        )
    except subprocess.TimeoutExpired as error:
        raise PipelineError("PROCESSING_TIMEOUT", "OCR quá thời gian.") from error
    except OSError as error:
        raise PipelineError("PROVIDER_UNAVAILABLE", "Không khởi động được PaddleOCR.") from error
    if completed.returncode == 2:
        raise PipelineError("PADDLE_MODEL_UNAVAILABLE", "Không khởi tạo được PaddleOCR.")
    if completed.returncode == 4:
        raise PipelineError("INVALID_OCR_OUTPUT", "PaddleOCR trả dữ liệu không hợp lệ.")
    if completed.returncode:
        raise PipelineError("PROVIDER_FAILED", "PaddleOCR không xử lý được tài liệu.")
    try:
        if len(completed.stdout) > 4 * 1024 * 1024:
            raise ValueError("Paddle response too large")
        result = PaddleResult.model_validate_json(completed.stdout)
        if result.versions != {"paddleocr": "3.6.0", "paddlepaddle": "3.3.1", "paddlex": "3.6.0"}:
            raise ValueError("Unexpected Paddle runtime versions")
    except ValueError as error:
        raise PipelineError("INVALID_OCR_OUTPUT", "PaddleOCR trả dữ liệu không hợp lệ.") from error
    return result, {
        "engine_version": result.versions["paddleocr"],
        "engine": "paddleocr",
        "engine_packages": result.versions,
        "model_revision": manifest["version"],
        "model_sha256": {
            f"{role}/{name}": digest
            for role, model in manifest["models"].items()
            for name, digest in model["files"].items()
        },
        "model_revisions": {role: model["revision"] for role, model in manifest["models"].items()},
    }
