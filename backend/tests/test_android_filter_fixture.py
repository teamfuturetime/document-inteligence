from concurrent.futures import ThreadPoolExecutor
from threading import Event

from android_filter_server import filter_app
from android_library_server import CONFIRMED_ID
from fastapi.testclient import TestClient
from test_android_library_fixture import login


def test_global_combined_filters_and_manual_fault_recovery(tmp_path):
    with TestClient(filter_app(tmp_path / "runtime")) as api:
        login(api, "alpha")
        before = api.get("/__library/stats").json()
        path = "/api/v1/documents?document_type=hoa_don&status=succeeded&limit=10&offset=0"
        match = api.get(path).json()
        assert match["total"] == 1 and match["items"][0]["document_id"] == CONFIRMED_ID
        assert api.get(path.replace("hoa_don", "don_de_nghi")).json()["total"] == 0
        assert api.post("/__filters/fail").status_code == 200
        assert api.get(path).status_code == 503
        assert api.get(path).json() == match
        state = api.get("/__filters/state").json()
        assert [item["result"] for item in state["reads"]] == [200, 200, "controlled_503", 200]
        assert state["reads"][0]["query"]["document_type"] == "hoa_don"
        assert api.get("/__library/stats").json() == before


def test_shrink_is_explicit_reversible_and_preserves_all_persisted_rows(tmp_path):
    with TestClient(filter_app(tmp_path / "runtime")) as api:
        login(api, "alpha")
        before = api.get("/__library/stats").json()
        assert api.post("/__filters/shrink").status_code == 200
        last = api.get("/api/v1/documents?offset=10&limit=10").json()
        assert last["total"] == 1 and last["items"] == []
        assert api.get("/api/v1/documents").json()["items"][0]["document_id"] == CONFIRMED_ID
        assert api.post("/__filters/restore").status_code == 200
        assert api.get("/api/v1/documents").json()["total"] == 11
        assert api.get("/__library/stats").json() == before


def test_held_response_allows_a_new_query_to_finish_before_release(tmp_path):
    with TestClient(filter_app(tmp_path / "runtime")) as api, ThreadPoolExecutor() as workers:
        login(api, "alpha")
        assert api.post("/__filters/hold").status_code == 200
        old = workers.submit(api.get, "/api/v1/documents?status=queued")
        # Poll boundedly using an Event, without assuming timing or making production changes.
        pause = Event()
        for _ in range(100):
            if api.get("/__filters/state").json()["held"]:
                break
            pause.wait(0.01)
        assert api.get("/__filters/state").json()["held"]
        assert not old.done()
        assert api.get("/api/v1/documents?status=succeeded").json()["total"] == 1
        assert api.post("/__filters/release").status_code == 200
        assert old.result(timeout=5).json()["total"] == 3
