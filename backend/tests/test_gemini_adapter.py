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


@pytest.mark.parametrize(("status", "count"), [(429, 2), (503, 2), (401, 1), (403, 1)])
def test_fallback_is_bounded(remote, status, count):
    settings, conn = remote
    settings.gemini_models.append("gemma-4-31b-it")
    settings.gemini_fallback_model = "gemma-4-31b-it"
    conn.getresponse.return_value.status = status
    with pytest.raises(PipelineError):
        gemini.read_invoice(settings, b"image")
    assert conn.request.call_count == count
    if count == 2:
        assert "gemma-4-31b-it" in conn.request.call_args.args[1]


def test_gemma_text_fallback(remote):
    settings, conn = remote
    settings.gemini_models.append("gemma-4-31b-it")
    settings.gemini_fallback_model = "gemma-4-31b-it"
    primary = MagicMock(status=503)
    fallback = MagicMock(status=200)
    raw = dict.fromkeys(gemini.BASE + gemini.HEAD)
    raw.update(items=[], invoice_number="0001")
    fallback.read.return_value = json.dumps(
        {
            "candidates": [
                {
                    "finishReason": "STOP",
                    "content": {"parts": [{"text": "```json\n" + json.dumps(raw) + "\n```"}]},
                }
            ]
        }
    )
    conn.getresponse.side_effect = [primary, fallback]
    result = gemini.read_invoice(settings, b"image")
    assert result["metadata"]["primary_error"] == "GEMINI_UNAVAILABLE"
    assert result["metadata"]["model"] == "gemma-4-31b-it"
    assert result["fields"][0]["normalized_value"] == "0001"


def test_fallback_timeout_is_separate(remote, monkeypatch):
    settings, _ = remote
    settings.gemini_models.append("gemma-4-31b-it")
    settings.gemini_fallback_model = "gemma-4-31b-it"
    timeouts = []

    def timed_out(settings, png):
        timeouts.append(settings.gemini_timeout_seconds)
        raise gemini.fail("TIMEOUT")

    monkeypatch.setattr(gemini, "generate", timed_out)
    with pytest.raises(gemini.GeminiAttemptsFailed):
        gemini.read_invoice(settings, b"synthetic")
    assert timeouts == [60, 120]
    assert settings.gemini_model == "gemini-test"


@pytest.mark.parametrize("printed", [None, "0"])
def test_summary_zeros_are_independent_of_line_discounts(remote, printed):
    settings, conn = remote
    response = conn.getresponse.return_value
    row = dict.fromkeys(gemini.COLUMNS)
    row.update(discount_amount="1.000", product_code="001")
    raw = dict.fromkeys(gemini.BASE + gemini.HEAD)
    raw.update(items=[row], discount_amount=printed, service_fee=printed)
    response.status = 200
    response.read.return_value = json.dumps(
        {
            "candidates": [
                {"finishReason": "STOP", "content": {"parts": [{"text": json.dumps(raw)}]}}
            ]
        }
    )
    result = gemini.read_invoice(settings, b"image")
    assert result["metadata"]["prompt_version"] == "vi-invoice-2"
    assert result["invoice"]["rows"][0]["cells"]["discount_amount"]["normalized_value"] == 1000
    for key in ("discount_amount", "service_fee"):
        cell = result["invoice"]["header"][key]
        assert cell["normalized_value"] == (None if printed is None else 0)
        assert cell["observation"] == ("unknown" if printed is None else "found")
