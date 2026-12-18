from concurrent.futures import ThreadPoolExecutor
from threading import Event

from android_history_fault_server import history_fault_app
from android_library_server import CONFIRMED_ID
from fastapi.testclient import TestClient
from test_android_library_fixture import login


def test_fault_controls_are_explicit_once_only_and_do_not_write_product_data(tmp_path):
    with TestClient(history_fault_app(tmp_path / "runtime")) as api:
        login(api, "alpha")
        before = api.get("/__library/stats").json()
        path = f"/api/v1/documents/{CONFIRMED_ID}/history"
        assert api.post("/__history/fail").status_code == 200
        assert api.get(path).status_code == 503
        assert len(api.get(path).json()["runs"]) == 2
        assert api.post("/__history/empty").status_code == 200
        assert api.get(path).json() == {"runs": [], "events": []}
        assert len(api.get(path).json()["events"]) == 4
        assert api.post("/__history/not-a-control").status_code == 404
        assert api.get("/__library/stats").json() == before


def test_held_history_does_not_block_another_document_and_releases_boundedly(tmp_path):
    with TestClient(history_fault_app(tmp_path / "runtime")) as api, ThreadPoolExecutor() as pool:
        login(api, "alpha")
        assert api.post("/__history/hold").status_code == 200
        held = pool.submit(api.get, f"/api/v1/documents/{CONFIRMED_ID}/history")
        pause = Event()
        for _ in range(100):
            if api.get("/__history/state").json()["held"]:
                break
            pause.wait(0.01)
        assert api.get("/__history/state").json()["held"]
        assert api.post("/__history/fail").status_code == 409
        assert len(api.get(f"/api/v1/documents/{1:032x}/history").json()["runs"]) == 1
        assert not held.done()
        assert api.post("/__history/release").status_code == 200
        assert len(held.result(timeout=5).json()["runs"]) == 2
