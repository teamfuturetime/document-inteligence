from document_pipeline.errors import PipelineError
from document_pipeline.paddle import PaddleRuntime
from fastapi.testclient import TestClient

from docintel.api.app import create_app
from docintel.config import Settings
from docintel.services import documents, readiness


def test_missing_paddle_assets_blocks_admission(monkeypatch, tmp_path):
    missing = PaddleRuntime(
        tmp_path / "missing_python", tmp_path / "worker", tmp_path, tmp_path / "manifest"
    )
    monkeypatch.setattr(documents, "paddle_runtime", lambda: missing)
    monkeypatch.setattr(readiness, "paddle_runtime", lambda: missing)
    settings = Settings(_env_file=None, runtime_dir=tmp_path, provider_mode="paddleocr")
    with TestClient(create_app(settings, start_worker=False)) as api:
        assert api.get("/api/v1/readiness").json()["provider"] == "unavailable"
        assert api.get("/api/v1/capabilities").json()["ocr_ready"] is False
        response = api.post(
            "/api/v1/documents",
            params={
                "document_type": "hoa_don",
                "data_origin": "synthetic",
                "filename": "sample.png",
            },
            content=b"missing",
        )
        assert response.status_code == 503
        assert response.json()["error"]["code"] == "PROVIDER_UNAVAILABLE"


def test_runtime_fault_is_persisted_without_google_or_other_engine(monkeypatch, tmp_path):
    import io

    from PIL import Image

    service = documents.DocumentService(
        Settings(_env_file=None, runtime_dir=tmp_path, provider_mode="paddleocr")
    )
    monkeypatch.setattr(service, "ensure_ready", lambda: True)
    data = io.BytesIO()
    Image.new("RGB", (40, 40), "white").save(data, "PNG")
    created = service.upload(data.getvalue(), "hoa_don", "synthetic", "sample.png", None)

    def fail(*args):
        raise PipelineError("PADDLE_MODEL_UNAVAILABLE", "model disappeared")

    def unexpected(*args):
        raise AssertionError("Unexpected Google inference")

    monkeypatch.setattr(service.pipeline, "run", fail)
    monkeypatch.setattr(documents, "read_invoice", unexpected)
    assert service.process_next()
    result = service.detail(created.document_id)
    assert result.run.status == "failed"
    assert result.run.error_code == "PADDLE_MODEL_UNAVAILABLE"
    assert result.run.metadata["local_engine"] == "paddleocr"


def test_missing_model_manifest_is_reported_without_tesseract(monkeypatch, tmp_path):
    interpreter = tmp_path / "python"
    worker = tmp_path / "recognize.py"
    interpreter.touch()
    worker.touch()
    missing = PaddleRuntime(interpreter, worker, tmp_path, tmp_path / "missing.json")
    monkeypatch.setattr(documents, "paddle_runtime", lambda: missing)
    monkeypatch.setattr(readiness, "paddle_runtime", lambda: missing)
    settings = Settings(_env_file=None, runtime_dir=tmp_path, provider_mode="paddleocr")

    def unexpected(*args, **kwargs):
        raise AssertionError("Unexpected Tesseract probe")

    monkeypatch.setattr(documents, "probe", unexpected)
    monkeypatch.setattr(readiness, "probe", unexpected)
    with TestClient(create_app(settings, start_worker=False)) as api:
        response = api.post(
            "/api/v1/documents",
            params={
                "document_type": "hoa_don",
                "data_origin": "synthetic",
                "filename": "sample.png",
            },
            content=b"missing",
        )
        assert response.status_code == 503
        assert response.json()["error"]["code"] == "PADDLE_MODEL_UNAVAILABLE"
