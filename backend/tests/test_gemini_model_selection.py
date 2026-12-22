import io
import json

import pytest
from document_pipeline.models import InferenceResult, Prediction, Token
from fastapi.testclient import TestClient
from PIL import Image

from docintel.adapters import gemini
from docintel.api.app import create_app
from docintel.config import Settings
from docintel.services.documents import DocumentService

MODELS = ["gemini-primary", "gemini-alt", "gemma-4-31b-it"]

INVOICE = {
    "invoice_number": "0000123",
    "invoice_date": "2026-12-21",
    "seller_name": "Công ty Mẫu",
    "total_amount": 30000,
    "currency": "VND",
}


def image_bytes(fmt="PNG"):
    stream = io.BytesIO()
    Image.new("RGB", (300, 200), "white").save(stream, format=fmt)
    return stream.getvalue()


def gemini_payload():
    row = dict.fromkeys(gemini.COLUMNS)
    row.update(
        product_code="001",
        product_name="Mẫu",
        quantity="1,5",
        unit_price="20.000",
        discount_amount="0",
        line_amount="30.000",
    )
    data = dict.fromkeys(gemini.BASE + gemini.HEAD)
    data.update(
        invoice_number="0004",
        seller_name="Mẫu",
        invoice_date="21/12/2026",
        total_amount="30.000",
        currency="VND",
        items=[row],
    )
    return {
        "candidates": [{"finishReason": "STOP", "content": {"parts": [{"text": json.dumps(data)}]}}]
    }


def local_inference(data, document_type):
    return InferenceResult(
        pipeline_version="unit-test",
        document_type=document_type,
        image_width=300,
        image_height=200,
        tokens=(
            Token(
                token_id="w0",
                line_id="0",
                text="source",
                box=(0.0, 0.0, 10.0, 10.0),
                confidence=0.9,
            ),
        ),
        fields=tuple(
            Prediction(
                field_id=key,
                raw_value=str(value),
                normalized_value=value,
                observation="found",
                evidence_token_ids=("w0",),
                ocr_score=0.9,
                candidate_count=1,
            )
            for key, value in INVOICE.items()
        ),
        warnings=(),
        metadata={"confidence_version": "unit-test-explicit", "prediction_source": "model"},
    )


def make_settings(tmp_path, **overrides):
    defaults = {
        "_env_file": None,
        "runtime_dir": tmp_path,
        "provider_mode": "tesseract",
        "gemini_enabled": True,
        "gemini_model": "gemini-primary",
        "gemini_fallback_model": "gemma-4-31b-it",
        "gemini_models": list(MODELS),
        "gemini_api_key": "sentinel",
    }
    defaults.update(overrides)
    return Settings(**defaults)


def upload(api, *, provider="gemini", send_to_google=True, model=None, key=None, content=None):
    params = {
        "document_type": "hoa_don",
        "data_origin": "synthetic",
        "provider": provider,
        "send_to_google": "true" if send_to_google else "false",
    }
    if model is not None:
        params["model"] = model
    headers = {"Content-Type": "application/octet-stream"}
    if key is not None:
        headers["Idempotency-Key"] = key
    return api.post(
        "/api/v1/documents",
        params=params,
        content=image_bytes() if content is None else content,
        headers=headers,
    )


def test_capabilities_expose_gemini_models_only_when_valid(tmp_path):
    with TestClient(create_app(make_settings(tmp_path / "valid"), start_worker=False)) as api:
        caps = api.get("/api/v1/capabilities").json()
        assert caps["gemini_error"] is None
        assert caps["gemini_model"] == "gemini-primary"
        assert caps["gemini_models"] == MODELS
        assert caps["gemini_fallback_model"] == "gemma-4-31b-it"

    for name, overrides, expected_error in (
        ("disabled", {"gemini_enabled": False}, "GEMINI_DISABLED"),
        ("missing_key", {"gemini_api_key": ""}, "GEMINI_MISSING_KEY"),
    ):
        settings = make_settings(tmp_path / name, **overrides)
        with TestClient(create_app(settings, start_worker=False)) as api:
            caps = api.get("/api/v1/capabilities").json()
            assert caps["gemini_error"] == expected_error
            assert caps["gemini_model"] is None
            assert caps["gemini_models"] == []
            assert caps["gemini_fallback_model"] is None


def test_auto_mode_falls_back_on_unavailable(tmp_path, monkeypatch):
    calls = []

    def mock_generate(settings, png):
        calls.append((settings.gemini_model, settings.gemini_timeout_seconds))
        if len(calls) == 1:
            raise gemini.fail("UNAVAILABLE")
        return gemini_payload()

    monkeypatch.setattr(gemini, "generate", mock_generate)
    with TestClient(create_app(make_settings(tmp_path), start_worker=False)) as api:
        queued = upload(api)
        assert queued.status_code == 202, queued.text
        doc_id = queued.json()["document_id"]
        assert api.app.state.documents.process_next()
        detail = api.get(f"/api/v1/documents/{doc_id}").json()
        assert calls == [("gemini-primary", 60), ("gemma-4-31b-it", 120)]
        assert detail["status"] == "succeeded"
        assert detail["run"]["metadata"]["model"] == "gemma-4-31b-it"
        assert detail["run"]["metadata"]["primary_model"] == "gemini-primary"
        assert detail["run"]["metadata"]["model_selection"] == "default"


@pytest.mark.parametrize("selected", ["gemini-alt", "gemini-primary"])
def test_explicit_model_does_not_fallback(tmp_path, monkeypatch, selected):
    calls = []

    def mock_generate(settings, png):
        calls.append((settings.gemini_model, settings.gemini_timeout_seconds))
        raise gemini.fail("UNAVAILABLE")

    monkeypatch.setattr(gemini, "generate", mock_generate)
    with TestClient(create_app(make_settings(tmp_path), start_worker=False)) as api:
        queued = upload(api, model=selected)
        assert queued.status_code == 202, queued.text
        doc_id = queued.json()["document_id"]
        assert queued.json()["run"]["metadata"]["model_selection"] == "explicit"
        assert queued.json()["run"]["metadata"]["fallback"] == ""
        assert api.app.state.documents.process_next()
        detail = api.get(f"/api/v1/documents/{doc_id}").json()
        assert calls == [(selected, 60)]
        assert detail["status"] == "failed"
        assert detail["run"]["error_code"] == "GEMINI_UNAVAILABLE"
        assert detail["run"]["metadata"]["model"] == selected
        assert detail["run"]["metadata"]["model_selection"] == "explicit"


def test_explicit_gemma_uses_fallback_timeout_without_fallback(tmp_path, monkeypatch):
    calls = []

    def mock_generate(settings, png):
        calls.append((settings.gemini_model, settings.gemini_timeout_seconds))
        return gemini_payload()

    monkeypatch.setattr(gemini, "generate", mock_generate)
    settings = make_settings(tmp_path)
    with TestClient(create_app(settings, start_worker=False)) as api:
        queued = upload(api, model="gemma-4-31b-it")
        assert queued.status_code == 202, queued.text
        doc_id = queued.json()["document_id"]
        assert api.app.state.documents.process_next()
        detail = api.get(f"/api/v1/documents/{doc_id}").json()
        assert calls == [("gemma-4-31b-it", settings.gemini_fallback_timeout_seconds)]
        assert detail["status"] == "succeeded"
        assert detail["run"]["metadata"]["model"] == "gemma-4-31b-it"
        assert detail["run"]["metadata"]["model_selection"] == "explicit"


def test_validation_rejects_unknown_or_local_model(tmp_path, monkeypatch):
    monkeypatch.setattr(DocumentService, "ensure_ready", lambda self: {})
    monkeypatch.setattr(gemini, "generate", lambda settings, png: gemini_payload())
    with TestClient(create_app(make_settings(tmp_path), start_worker=False)) as api:
        unknown = upload(api, model="gemini-not-allowed")
        assert unknown.status_code == 422
        assert unknown.json()["error"]["code"] == "GEMINI_INVALID_MODEL"

        local_with_model = upload(api, provider="local", send_to_google=False, model="gemini-alt")
        assert local_with_model.status_code == 422
        assert local_with_model.json()["error"]["code"] == "GEMINI_INVALID_MODEL"

        valid = upload(api, model="gemini-alt")
        assert valid.status_code == 202, valid.text
        doc_id = valid.json()["document_id"]
        assert api.app.state.documents.process_next()
        latest_run = api.get(f"/api/v1/documents/{doc_id}").json()["latest_run_id"]

        bad_reprocess = api.post(
            f"/api/v1/documents/{doc_id}/runs",
            json={
                "expected_run_id": latest_run,
                "provider": "gemini",
                "send_to_google": True,
                "model": "gemini-not-allowed",
            },
        )
        assert bad_reprocess.status_code == 422
        assert bad_reprocess.json()["error"]["code"] == "GEMINI_INVALID_MODEL"

        local_reprocess = api.post(
            f"/api/v1/documents/{doc_id}/runs",
            json={
                "expected_run_id": latest_run,
                "provider": "local",
                "send_to_google": False,
                "model": "gemini-alt",
            },
        )
        assert local_reprocess.status_code == 422
        assert local_reprocess.json()["error"]["code"] == "GEMINI_INVALID_MODEL"


def test_idempotency_conflicts_and_replay_for_model_selection(tmp_path, monkeypatch):
    monkeypatch.setattr(gemini, "generate", lambda settings, png: gemini_payload())
    content = image_bytes()
    with TestClient(create_app(make_settings(tmp_path), start_worker=False)) as api:
        first = upload(api, model="gemini-alt", key="explicit-key", content=content)
        assert first.status_code == 202, first.text
        doc_id = first.json()["document_id"]

        # Check replay and conflicts while queued.
        assert (
            upload(api, model="gemini-alt", key="explicit-key", content=content).json()[
                "document_id"
            ]
            == doc_id
        )
        diff_model = upload(api, model="gemini-primary", key="explicit-key", content=content)
        assert diff_model.status_code == 409
        assert diff_model.json()["error"]["code"] == "IDEMPOTENCY_CONFLICT"
        auto_conflict = upload(api, model=None, key="explicit-key", content=content)
        assert auto_conflict.status_code == 409
        assert auto_conflict.json()["error"]["code"] == "IDEMPOTENCY_CONFLICT"

        # Check replay and conflicts after completion.
        assert api.app.state.documents.process_next()
        assert (
            upload(api, model="gemini-alt", key="explicit-key", content=content).json()[
                "document_id"
            ]
            == doc_id
        )
        assert (
            upload(api, model="gemini-primary", key="explicit-key", content=content).status_code
            == 409
        )
        assert upload(api, model=None, key="explicit-key", content=content).status_code == 409

        # Auto (model=None) vs explicit default model must also conflict queued and completed.
        auto_doc = upload(api, model=None, key="auto-key", content=content)
        assert auto_doc.status_code == 202, auto_doc.text
        auto_id = auto_doc.json()["document_id"]
        assert (
            upload(api, model=None, key="auto-key", content=content).json()["document_id"]
            == auto_id
        )
        explicit_default = upload(api, model="gemini-primary", key="auto-key", content=content)
        assert explicit_default.status_code == 409
        assert explicit_default.json()["error"]["code"] == "IDEMPOTENCY_CONFLICT"

        assert api.app.state.documents.process_next()
        assert (
            upload(api, model=None, key="auto-key", content=content).json()["document_id"]
            == auto_id
        )
        assert (
            upload(api, model="gemini-primary", key="auto-key", content=content).status_code == 409
        )


def test_worker_fails_explicit_run_on_config_drift(tmp_path, monkeypatch):
    calls = []
    monkeypatch.setattr(gemini, "generate", lambda settings, png: calls.append(settings))
    with TestClient(create_app(make_settings(tmp_path), start_worker=False)) as api:
        queued = upload(api, model="gemini-alt")
        assert queued.status_code == 202, queued.text
        doc_id = queued.json()["document_id"]
        api.app.state.documents.settings.gemini_models = ["gemini-primary", "gemma-4-31b-it"]
        assert api.app.state.documents.process_next()
        detail = api.get(f"/api/v1/documents/{doc_id}").json()
        assert calls == []
        assert detail["status"] == "failed"
        assert detail["run"]["error_code"] == "GEMINI_CONFIG_CHANGED"


def test_reprocess_switches_local_server_explicit_and_back(tmp_path, monkeypatch):
    monkeypatch.setattr(DocumentService, "ensure_ready", lambda self: {})
    calls = []

    def mock_generate(settings, png):
        calls.append(settings.gemini_model)
        return gemini_payload()

    monkeypatch.setattr(gemini, "generate", mock_generate)
    with TestClient(create_app(make_settings(tmp_path), start_worker=False)) as api:
        monkeypatch.setattr(api.app.state.documents.pipeline, "run", local_inference)
        # 1. Local upload -> process -> confirm -> export v1.0.0.
        queued_local = upload(api, provider="local", send_to_google=False)
        assert queued_local.status_code == 202, queued_local.text
        doc_id = queued_local.json()["document_id"]
        url = f"/api/v1/documents/{doc_id}"
        assert api.app.state.documents.process_next()
        run1 = api.get(url).json()
        assert run1["status"] == "succeeded"
        assert (
            api.post(
                f"{url}/confirm",
                json={"run_id": run1["latest_run_id"], "expected_revision": 1},
            ).status_code
            == 200
        )
        export1 = api.get(f"{url}/export", params={"run_id": run1["latest_run_id"], "revision": 1})
        assert export1.status_code == 200
        assert export1.json()["schema_version"] == "1.0.0"

        # 2. Reprocess with Gemini explicit model -> process -> confirm -> export v2.0.0.
        queued_gemini = api.post(
            f"{url}/runs",
            json={
                "expected_run_id": run1["latest_run_id"],
                "provider": "gemini",
                "send_to_google": True,
                "model": "gemini-alt",
            },
        )
        assert queued_gemini.status_code == 202, queued_gemini.text
        assert api.app.state.documents.process_next()
        run2 = api.get(url).json()
        assert run2["status"] == "succeeded"
        assert calls == ["gemini-alt"]
        assert run2["run"]["metadata"]["model"] == "gemini-alt"
        assert run2["run"]["metadata"]["model_selection"] == "explicit"
        assert (
            api.post(
                f"{url}/confirm",
                json={"run_id": run2["latest_run_id"], "expected_revision": 1},
            ).status_code
            == 200
        )
        export2 = api.get(f"{url}/export", params={"run_id": run2["latest_run_id"], "revision": 1})
        assert export2.status_code == 200
        assert export2.json()["schema_version"] == "2.0.0"

        # 3. Reprocess back to Local -> process -> confirm -> export v1.0.0.
        queued_back = api.post(
            f"{url}/runs",
            json={
                "expected_run_id": run2["latest_run_id"],
                "provider": "local",
                "send_to_google": False,
            },
        )
        assert queued_back.status_code == 202, queued_back.text
        assert api.app.state.documents.process_next()
        run3 = api.get(url).json()
        assert run3["status"] == "succeeded"
        assert run3["run"]["invoice"] is None
        assert (
            api.post(
                f"{url}/confirm",
                json={"run_id": run3["latest_run_id"], "expected_revision": 1},
            ).status_code
            == 200
        )
        export3 = api.get(f"{url}/export", params={"run_id": run3["latest_run_id"], "revision": 1})
        assert export3.status_code == 200
        assert export3.json()["schema_version"] == "1.0.0"

        # Verify history has all 3 runs and exact reprocess_requested event metadata.
        history = api.get(f"{url}/history").json()
        assert len(history["runs"]) == 3
        events = [e for e in history["events"] if e["action"] == "reprocess_requested"]
        assert len(events) == 2
        by_run = {e["run_id"]: e["changes"] for e in events}
        assert by_run[run2["latest_run_id"]] == {
            "previous_run_id": run1["latest_run_id"],
            "provider": "gemini",
            "model": "gemini-alt",
            "model_selection": "explicit",
        }
        assert by_run[run3["latest_run_id"]] == {
            "previous_run_id": run2["latest_run_id"],
            "provider": "local",
        }
