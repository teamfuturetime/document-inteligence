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


def test_paddle_settings_accept_explicit_engine_and_reject_unknown():
    from pydantic import ValidationError

    from docintel.config import Settings

    assert Settings(_env_file=None, provider_mode="paddleocr").provider_mode == "paddleocr"
    with pytest.raises(ValidationError):
        Settings(_env_file=None, provider_mode="auto")


def test_paddle_readiness_checks_selected_engine_even_with_gemini(monkeypatch, tmp_path):
    from docintel.config import Settings
    from docintel.services import readiness

    settings = Settings(_env_file=None, runtime_dir=tmp_path, provider_mode="paddleocr")
    monkeypatch.setattr(readiness, "probe", lambda *a, **k: pytest.fail("Unexpected Tesseract"))
    monkeypatch.setattr(readiness, "probe_paddle", lambda *a, **k: True)
    assert readiness.provider_at_startup(settings) == "ready"

    def failure(*a, **k):
        raise PipelineError("PROVIDER_UNAVAILABLE", "unavailable")

    monkeypatch.setattr(readiness, "probe_paddle", failure)
    assert readiness.provider_at_startup(settings) == "unavailable"
