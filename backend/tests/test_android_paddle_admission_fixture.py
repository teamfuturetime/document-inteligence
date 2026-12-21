from io import BytesIO

import pytest
from android_paddle_admission_server import paddle_admission_app
from fastapi.testclient import TestClient
from PIL import Image
from test_android_library_fixture import login
from test_android_reprocess_fixture import complete, headers, prepare

from docintel.api.models import Capabilities
from docintel.domain.documents import DocumentDetail
from docintel.services import documents, local_ocr


def image():
    raw = BytesIO()
    Image.new("RGB", (120, 80), "white").save(raw, format="PNG")
    return raw.getvalue()


def test_explicit_simulation_opt_in_is_required(tmp_path):
    with pytest.raises(ValueError, match="Explicit controlled"):
        paddle_admission_app(tmp_path / "runtime", controlled_paddle=False)


def test_upload_is_real_persistence_but_never_initializes_paddle_or_google(tmp_path, monkeypatch):
    def forbidden(*args, **kwargs):
        raise AssertionError("Controlled fixture attempted a real Paddle asset/model call")

    monkeypatch.setattr(documents, "paddle_runtime", forbidden)
    monkeypatch.setattr(documents, "verify_paddle_assets", forbidden)
    monkeypatch.setattr(local_ocr, "probe_paddle", forbidden)
    with TestClient(paddle_admission_app(tmp_path / "runtime", controlled_paddle=True)) as api:
        cap = api.get("/api/v1/capabilities")
        assert cap.headers["x-controlled-fixture"].endswith("no-ocr")
        model = Capabilities.model_validate_json(cap.content)
        assert model.provider_mode == "paddleocr" and model.ocr_ready is True
        assert model.supported_schemas == ["hoa_don@1.0.0"]
        assert api.app.state.documents.settings.gemini_enabled is False
        login(api, "alpha")
        response = api.post(
            "/api/v1/documents",
            params={"document_type": "hoa_don", "data_origin": "synthetic"},
            content=image(),
            headers=headers(api) | {"Content-Type": "image/png"},
        )
        assert response.status_code == 202, response.text
        detail = DocumentDetail.model_validate_json(response.content)
        assert detail.run.status == "queued"
        assert detail.run.metadata["local_engine"] == "paddleocr"
        path = f"/api/v1/documents/{detail.document_id}"
        assert api.post("/__paddle/profile", json={"max_upload_bytes": 1}).status_code == 200
        assert api.post("/__reprocess/not-ready").status_code == 200
        assert api.get(path).json()["latest_run_id"] == detail.run.run_id
        trace = api.get("/__paddle/stats").json()
        assert trace["upload_posts"] == trace["upload_acks"] == 1
        assert trace["document_gets"] == 1
        assert not trace["ocr_executed"] and not trace["google_executed"]
        login(api, "beta")
        assert api.get(path).status_code == 404


def test_real_paddle_route_rejects_unsupported_application_without_a_document(tmp_path):
    with TestClient(paddle_admission_app(tmp_path / "runtime", controlled_paddle=True)) as api:
        login(api, "alpha")
        before = api.get("/__reprocess/stats").json()
        denied = api.post(
            "/api/v1/documents",
            params={"document_type": "don_de_nghi", "data_origin": "synthetic"},
            content=image(),
            headers=headers(api) | {"Content-Type": "image/png"},
        )
        assert denied.status_code == 422 and denied.json()["error"]["code"] == "UNSUPPORTED_SCHEMA"
        after = api.get("/__reprocess/stats").json()
        assert after["documents"] == before["documents"] and after["runs"] == before["runs"]


def test_paddle_reprocess_keeps_expected_run_cas_and_old_confirmed_review(tmp_path):
    with TestClient(paddle_admission_app(tmp_path / "runtime", controlled_paddle=True)) as api:
        path, old, auth = prepare(api)
        before = api.get("/__reprocess/stats").json()
        accepted = api.post(path + "/runs", json={"expected_run_id": old}, headers=auth)
        assert accepted.status_code == 202
        assert accepted.json()["run"]["metadata"]["local_engine"] == "paddleocr"
        assert (
            api.post(path + "/runs", json={"expected_run_id": old}, headers=auth).status_code == 409
        )
        latest = complete(api, path)
        assert latest["latest_run_id"] != old and latest["review"]["revision"] == 1
        previous = api.get(path, params={"run_id": old}).json()
        assert (
            previous["review"]["revision"] == 3
            and previous["review"]["review_status"] == "confirmed"
        )
        after = api.get("/__reprocess/stats").json()
        assert after["documents"] == before["documents"] and after["runs"] == before["runs"] + 1
        assert after["posts"] == before["posts"] + 2
        assert after["events"] == before["events"] + 2
        assert after["ocr_executed"] is False


def test_paddle_unknown_ack_read_recovery_does_not_replay_a_write(tmp_path):
    with TestClient(paddle_admission_app(tmp_path / "runtime", controlled_paddle=True)) as api:
        path, old, auth = prepare(api)
        before = api.get("/__reprocess/stats").json()
        api.post("/__reprocess/truncate")
        response = api.post(path + "/runs", json={"expected_run_id": old}, headers=auth)
        assert response.status_code == 202
        with pytest.raises(ValueError):
            response.json()
        api.post("/__reprocess/not-ready")
        api.post("/__paddle/profile", json={"max_upload_bytes": 1, "upload_media_types": []})
        latest = complete(api, path)
        assert latest["latest_run_id"] != old
        after = api.get("/__reprocess/stats").json()
        assert after["posts"] == before["posts"] + 1 and after["runs"] == before["runs"] + 1


def test_control_rejects_unknown_fields_types_and_invalid_budget(tmp_path):
    with TestClient(paddle_admission_app(tmp_path / "runtime", controlled_paddle=True)) as api:
        for value in (
            {"gemini_model": "not-allowed"},
            {"max_upload_bytes": 0},
            {"provider_mode": "unknown"},
            {"ocr_ready": "true"},
            [],
        ):
            assert api.post("/__paddle/profile", json=value).status_code == 422
