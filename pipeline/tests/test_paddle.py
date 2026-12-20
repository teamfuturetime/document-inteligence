import hashlib
import json
import subprocess

import pytest
from pydantic import ValidationError

from document_pipeline.errors import PipelineError
from document_pipeline.paddle import PaddleResult, PaddleRuntime, recognize_raw
from document_pipeline.preprocessing import PreparedImage


def payload():
    return {
        "lines": [
            {"text": "Hóa đơn", "polygon": [[1, 1], [10, 1], [10, 5], [1, 5]], "confidence": None}
        ],
        "versions": {"paddleocr": "3.6.0", "paddlepaddle": "3.3.1", "paddlex": "3.6.0"},
    }


def test_preserves_raw_polygon_and_unknown_confidence():
    result = PaddleResult.model_validate_json(json.dumps(payload()))
    assert result.lines[0].polygon == ((1.0, 1.0), (10.0, 1.0), (10.0, 5.0), (1.0, 5.0))
    assert result.lines[0].text == "Hóa đơn"
    assert result.lines[0].confidence is None


@pytest.mark.parametrize("field,value", [("confidence", 1.01), ("text", ""), ("polygon", [[0, 0]])])
def test_rejects_malformed_raw_lines(field, value):
    data = payload()
    data["lines"][0][field] = value
    with pytest.raises(ValidationError):
        PaddleResult.model_validate_json(json.dumps(data))


@pytest.fixture
def runtime(tmp_path):
    python = tmp_path / "python"
    worker = tmp_path / "worker.py"
    python.touch()
    worker.touch()
    models = tmp_path / "models"
    manifest = {"version": "fixture", "models": {}}
    for role in ("det", "rec"):
        directory = models / role
        directory.mkdir(parents=True)
        (directory / "file").write_bytes(b"fixture")
        manifest["models"][role] = {
            "id": role,
            "revision": "fixture",
            "files": {"file": hashlib.sha256(b"fixture").hexdigest()},
        }
    lock = tmp_path / "models.json"
    lock.write_text(json.dumps(manifest), encoding="utf-8")
    return PaddleRuntime(python, worker, models, lock)


@pytest.fixture
def page():
    return PreparedImage(b"synthetic IPC bytes", 10, 10, 10, 10, {})


def test_recognition_uses_bytes_and_returns_provenance(runtime, page, monkeypatch):
    def execute(command, **kwargs):
        assert kwargs["input"] == page.png
        assert kwargs["timeout"] > 0
        assert kwargs["capture_output"]
        return subprocess.CompletedProcess(command, 0, json.dumps(payload()).encode(), b"private")

    monkeypatch.setattr(subprocess, "run", execute)
    result, metadata = recognize_raw(page, runtime, 30)
    assert result.lines[0].text == "Hóa đơn"
    assert metadata["engine"] == "paddleocr"
    assert metadata["model_revisions"] == {"det": "fixture", "rec": "fixture"}


@pytest.mark.parametrize(
    "status,code",
    [
        (2, "PADDLE_MODEL_UNAVAILABLE"),
        (3, "PROVIDER_FAILED"),
        (4, "INVALID_OCR_OUTPUT"),
        (0, "INVALID_OCR_OUTPUT"),
    ],
)
def test_worker_failure_is_safe(runtime, page, monkeypatch, status, code):
    monkeypatch.setattr(
        subprocess,
        "run",
        lambda *args, **kwargs: subprocess.CompletedProcess(
            args[0], status, b"invalid", b"private failure"
        ),
    )
    with pytest.raises(PipelineError) as error:
        recognize_raw(page, runtime, 30)
    assert error.value.code == code
    assert "private failure" not in str(error.value)


def test_empty_response_is_not_a_provider_failure(runtime, page, monkeypatch):
    data = payload()
    data["lines"] = []
    monkeypatch.setattr(
        subprocess,
        "run",
        lambda *args, **kwargs: subprocess.CompletedProcess(
            args[0], 0, json.dumps(data).encode(), b""
        ),
    )
    result, _ = recognize_raw(page, runtime, 30)
    assert not result.lines


def test_model_corruption_stops_before_worker_start(runtime, page, monkeypatch):
    (runtime.models / "det/file").write_bytes(b"corrupt")
    monkeypatch.setattr(subprocess, "run", lambda *args, **kwargs: pytest.fail("worker started"))
    with pytest.raises(PipelineError) as error:
        recognize_raw(page, runtime, 30)
    assert error.value.code == "PADDLE_MODEL_UNAVAILABLE"


def test_timeout_is_not_a_fallback(runtime, page, monkeypatch):
    def timeout(command, **kwargs):
        raise subprocess.TimeoutExpired(command, kwargs["timeout"])

    monkeypatch.setattr(subprocess, "run", timeout)
    with pytest.raises(PipelineError) as error:
        recognize_raw(page, runtime, 30)
    assert error.value.code == "PROCESSING_TIMEOUT"


def test_missing_runtime_is_unavailable(runtime, page, monkeypatch):
    runtime.python.unlink()
    monkeypatch.setattr(subprocess, "run", lambda *args, **kwargs: pytest.fail("worker started"))
    with pytest.raises(PipelineError) as error:
        recognize_raw(page, runtime, 30)
    assert error.value.code == "PROVIDER_UNAVAILABLE"


@pytest.mark.parametrize("problem", ["version", "oversize"])
def test_rejects_unpinned_or_oversized_worker_response(runtime, page, monkeypatch, problem):
    data = payload()
    data["versions"]["paddleocr"] = "9.9.9"
    output = json.dumps(data).encode() if problem == "version" else b"x" * (4 * 1024 * 1024 + 1)
    monkeypatch.setattr(
        subprocess,
        "run",
        lambda *args, **kwargs: subprocess.CompletedProcess(args[0], 0, output, b""),
    )
    with pytest.raises(PipelineError) as error:
        recognize_raw(page, runtime, 30)
    assert error.value.code == "INVALID_OCR_OUTPUT"
