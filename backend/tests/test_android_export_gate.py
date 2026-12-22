import time
from concurrent.futures import ThreadPoolExecutor

from android_invoice_export_server import export_app
from android_invoice_server import INVOICE_ID, INVOICE_RUN
from fastapi.testclient import TestClient
from test_android_library_fixture import login


def headers(api):
    return {
        "Origin": "http://localhost:5173",
        "X-CSRF-Token": api.get("/api/v1/auth/session").json()["csrf_token"],
    }


def test_export_gate_requires_real_session_csrf_and_separates_owners(tmp_path):
    with TestClient(export_app(tmp_path / "runtime")) as api:
        path = "/api/v1/__export225/hold"
        assert api.get(path).status_code == 401
        assert api.post(path + "/arm").status_code == 401
        login(api, "alpha")
        assert api.post(path + "/arm").status_code == 403
        assert (
            api.post(
                path + "/arm", headers={**headers(api), "Origin": "http://invalid.test"}
            ).status_code
            == 403
        )
        assert api.post(path + "/arm", headers=headers(api)).status_code == 200
        assert api.get(path).json() == {"claimed": False, "waiting": False}
        login(api, "beta")
        assert api.get(path).json() == {"claimed": False, "waiting": False}
        assert api.post(path + "/unknown", headers=headers(api)).status_code == 404


def test_export_response_is_held_after_exact_capture_and_released_without_replay(tmp_path):
    with TestClient(export_app(tmp_path / "runtime")) as api:
        login(api, "alpha")
        csrf = headers(api)
        assert api.post("/api/v1/__export225/hold/arm", headers=csrf).status_code == 200
        before = api.get("/__library/stats").json()
        with ThreadPoolExecutor(max_workers=1) as pool:
            pending = pool.submit(
                api.get,
                f"/api/v1/documents/{INVOICE_ID}/export",
                params={"run_id": INVOICE_RUN, "revision": 1},
            )
            try:
                deadline = time.monotonic() + 5
                while not api.get("/api/v1/__export225/hold").json()["waiting"]:
                    assert time.monotonic() < deadline
                    time.sleep(0.01)
                assert not pending.done()
                captured = api.get(f"/api/v1/__export225/last/{INVOICE_ID}")
                assert captured.status_code == 200
                assert api.post("/api/v1/__export225/hold/arm", headers=csrf).status_code == 409
            finally:
                assert api.post("/api/v1/__export225/hold/release", headers=csrf).status_code == 200
            response = pending.result(timeout=5)
        assert response.status_code == 200
        assert response.content == captured.content
        assert api.get("/api/v1/__export225/hold").json() == {"claimed": True, "waiting": False}
        counts = api.get("/__invoice219/stats").json()
        assert counts["export_gets"] == counts["export_events"] == 1
        after = api.get("/__library/stats").json()
        assert after["document_writes"] == before["document_writes"] == 0
        assert after["revisions"] == before["revisions"]
