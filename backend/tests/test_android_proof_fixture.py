"""Verify the disposable native-session harness separately from the production app."""

from android_session_server import SYNTHETIC_PASSWORD, proof_app
from fastapi.testclient import TestClient

from docintel.api.app import create_app
from docintel.config import Settings

ORIGIN = "http://localhost:5173"


def test_fixture_seeds_owned_documents_without_claiming_ocr(tmp_path):
    with TestClient(proof_app(tmp_path / "fixture")) as api:
        state = api.post(
            "/api/v1/auth/login",
            json={"username": "alpha", "password": SYNTHETIC_PASSWORD},
            headers={"Origin": ORIGIN, "X-Requested-With": "docintel"},
        ).json()
        assert state["user"]["username"] == "alpha"
        assert api.get("/api/v1/documents").json()["total"] == 1
        assert api.get("/api/v1/documents/" + "a" * 32).status_code == 200
        assert api.get("/api/v1/documents/" + "b" * 32).status_code == 404
        assert api.get("/api/v1/readiness").status_code == 503
        assert api.get("/api/v1/capabilities").json()["ocr_ready"] is False
        assert api.post("/__proof/expire/alpha").status_code == 200
        assert api.get("/api/v1/auth/session").json()["user"] is None


def test_control_routes_never_exist_in_the_production_factory(tmp_path):
    app = create_app(Settings(_env_file=None, runtime_dir=tmp_path), start_worker=False)
    with TestClient(app) as api:
        for operation in ("expire", "revoke"):
            assert api.post(f"/__proof/{operation}/alpha").status_code == 404
