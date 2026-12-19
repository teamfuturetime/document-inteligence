from android_history_server import OLD_RUN, PRIVATE_CHANGE, history_app
from android_library_server import CONFIRMED_ID, CONFIRMED_RUN
from fastapi.testclient import TestClient
from test_android_library_fixture import login


def test_seeded_history_has_two_runs_and_save_confirm_export_metadata_without_ocr(tmp_path):
    with TestClient(history_app(tmp_path / "runtime")) as api:
        login(api, "alpha")
        before = api.get("/__library/stats").json()
        path = f"/api/v1/documents/{CONFIRMED_ID}"
        detail = api.get(path).json()
        history = api.get(path + "/history").json()
        assert detail["latest_run_id"] == CONFIRMED_RUN
        assert [run["run_id"] for run in history["runs"]] == [OLD_RUN, CONFIRMED_RUN]
        assert [event["action"] for event in history["events"]] == [
            "future_private_action",
            "exported",
            "confirmed",
            "review_saved",
        ]
        assert [event["revision"] for event in history["events"]] == [None, 3, 3, 2]
        assert all(event["changes"]["private"] == PRIVATE_CHANGE for event in history["events"])
        assert (
            detail["review"]["revision"] == 3
            and detail["review"]["effective_data"]["total_amount"] == 0
        )
        assert api.get("/__library/stats").json() == before
        assert before["ocr_executed"] is False and before["document_writes"] == 0


def test_history_is_owner_scoped_and_pending_documents_have_no_events(tmp_path):
    with TestClient(history_app(tmp_path / "runtime")) as api:
        login(api, "alpha")
        pending = api.get(f"/api/v1/documents/{1:032x}/history").json()
        assert len(pending["runs"]) == 1 and pending["events"] == []
        login(api, "beta")
        assert api.get(f"/api/v1/documents/{CONFIRMED_ID}/history").status_code == 404
        assert len(api.get(f"/api/v1/documents/{'b' * 32}/history").json()["runs"]) == 1
