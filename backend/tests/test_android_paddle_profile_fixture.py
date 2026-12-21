import pytest
from android_invoice_server import INVOICE_ID
from android_library_server import CONFIRMED_ID
from android_paddle_profile_server import CONTROLLED_HEADERS, paddle_profile_app
from fastapi.testclient import TestClient
from test_android_library_fixture import login

from docintel.api.models import Capabilities
from docintel.domain.documents import DocumentDetail
from docintel.domain.operations import Readiness
from docintel.services import local_ocr


@pytest.mark.parametrize("ready", [False, True])
def test_canonical_operational_profile_is_explicitly_controlled_and_never_probes_paddle(
    tmp_path, monkeypatch, ready
):
    def unexpected(*args, **kwargs):
        raise AssertionError("This fixture must not initialize Paddle or its assets")

    monkeypatch.setattr(local_ocr, "probe_paddle", unexpected)
    with TestClient(paddle_profile_app(tmp_path / "runtime", ready=ready)) as api:
        before = api.get("/__library/stats").json()
        response = api.get("/api/v1/readiness")
        assert response.status_code == (200 if ready else 503)
        assert (
            response.headers["x-controlled-fixture"] == CONTROLLED_HEADERS["X-Controlled-Fixture"]
        )
        report = Readiness.model_validate_json(response.content)
        assert report.provider_mode == "paddleocr"
        assert report.provider == ("ready" if ready else "unavailable")
        cap_response = api.get("/api/v1/capabilities")
        cap = Capabilities.model_validate_json(cap_response.content)
        assert cap.provider_mode == "paddleocr" and cap.ocr_ready is ready
        assert cap.supported_schemas == ["hoa_don@1.0.0"]
        assert cap.gemini_error == "GEMINI_DISABLED" and cap.gemini_model is None
        assert api.app.state.documents.settings.provider_mode == "unconfigured"
        assert api.app.state.documents.settings.gemini_enabled is False
        assert api.get("/__library/stats").json() == before


def test_profile_preserves_real_session_owner_isolation_and_v1_v2_readback(tmp_path):
    with TestClient(paddle_profile_app(tmp_path / "runtime")) as api:
        before = api.get("/__library/stats").json()
        assert api.get("/api/v1/documents").status_code == 401
        login(api, "alpha")
        for document_id in (CONFIRMED_ID, INVOICE_ID):
            response = api.get(f"/api/v1/documents/{document_id}")
            assert response.status_code == 200
            detail = DocumentDetail.model_validate_json(response.content)
            assert detail.review.review_status == "confirmed"
            assert (detail.run.invoice is not None) == (document_id == INVOICE_ID)
        login(api, "beta")
        for document_id in (CONFIRMED_ID, INVOICE_ID):
            assert api.get(f"/api/v1/documents/{document_id}").status_code == 404
        after = api.get("/__library/stats").json()
        assert after == before
        counters = api.get("/__invoice219/stats").json()
        assert counters["export_gets"] == counters["export_events"] == 0


def test_reported_paddle_readiness_does_not_enable_the_underlying_provider(tmp_path):
    with TestClient(paddle_profile_app(tmp_path / "runtime")) as api:
        login(api, "alpha")
        before = api.get("/__library/stats").json()
        response = api.post(
            "/api/v1/documents",
            content=b"not-an-image",
            params={"document_type": "hoa_don", "data_origin": "synthetic"},
            headers={
                "Origin": "http://localhost:5173",
                "X-CSRF-Token": api.get("/api/v1/auth/session").json()["csrf_token"],
            },
        )
        assert response.status_code == 503
        after = api.get("/__library/stats").json()
        for key in ("documents", "runs", "revisions", "events"):
            assert after[key] == before[key]
        assert after["ocr_executed"] is False
