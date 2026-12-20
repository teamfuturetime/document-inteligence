from pathlib import Path

import pytest
from document_pipeline.errors import PipelineError
from document_pipeline.paddle import PaddleRuntime

from docintel.services.local_ocr import verify_paddle_assets


def test_missing_optional_interpreter(tmp_path: Path):
    runtime = PaddleRuntime(
        tmp_path / "python", tmp_path / "worker", tmp_path, tmp_path / "models.json"
    )
    with pytest.raises(PipelineError) as error:
        verify_paddle_assets(runtime)
    assert error.value.code == "PROVIDER_UNAVAILABLE"


def test_missing_manifest_is_model_error(tmp_path: Path):
    python = tmp_path / "python"
    worker = tmp_path / "worker"
    python.touch()
    worker.touch()
    runtime = PaddleRuntime(python, worker, tmp_path, tmp_path / "models.json")
    with pytest.raises(PipelineError) as error:
        verify_paddle_assets(runtime)
    assert error.value.code == "PADDLE_MODEL_UNAVAILABLE"
