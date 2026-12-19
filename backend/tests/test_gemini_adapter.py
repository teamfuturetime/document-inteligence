import json
from unittest.mock import MagicMock

import pytest
from document_pipeline.errors import PipelineError

from docintel.adapters import gemini
from docintel.config import Settings


@pytest.fixture
def remote(monkeypatch):
    settings = Settings(
        _env_file=None,
        gemini_enabled=True,
        gemini_api_key="sentinel",
        gemini_models=["gemini-test"],
        gemini_model="gemini-test",
    )
    conn = MagicMock()
    monkeypatch.setattr(gemini, "HTTPSConnection", lambda *a, **kw: conn)
    return settings, conn


@pytest.mark.parametrize(
    ("status", "code"),
    [
        (401, "AUTH"),
        (403, "AUTH"),
        (404, "MODEL_UNAVAILABLE"),
        (429, "QUOTA"),
        (503, "UNAVAILABLE"),
        (504, "TIMEOUT"),
    ],
)
def test_no_retries(remote, status, code):
    settings, conn = remote
    conn.getresponse.return_value.status = status
    with pytest.raises(PipelineError) as error:
        gemini.read_invoice(settings, b"image")
    assert error.value.code == "GEMINI_" + code
    conn.request.assert_called_once()
    method, path, body, headers = conn.request.call_args.args
    assert method == "POST" and "sentinel" not in path + body.decode()
    assert headers["x-goog-api-key"] == "sentinel"


def test_truncated(remote):
    settings, conn = remote
    response = conn.getresponse.return_value
    response.status = 200
    response.read.return_value = json.dumps({"candidates": [{"finishReason": "MAX_TOKENS"}]})
    with pytest.raises(PipelineError) as error:
        gemini.read_invoice(settings, b"image")
    assert error.value.code == "GEMINI_TRUNCATED"
