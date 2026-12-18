from concurrent.futures import ThreadPoolExecutor
from threading import Event

import pytest
from android_reprocess_server import reprocess_app
from fastapi.testclient import TestClient
from test_android_library_fixture import login


def headers(api):
    return {
        "Origin": "http://localhost:5173",
        "X-Requested-With": "docintel",
        "X-CSRF-Token": api.get("/api/v1/auth/session").json()["csrf_token"],
    }


def prepare(api):
    login(api, "alpha")
    value = api.post("/__reprocess/new").json()
    return f"/api/v1/documents/{value['document_id']}", value["run_id"], headers(api)


def complete(api, path):
    result = None
    for _ in range(3):
        result = api.get(path).json()
    return result


def test_fixture_requires_explicit_controlled_admission_opt_in(tmp_path):
    with pytest.raises(ValueError, match="Explicit controlled"):
        reprocess_app(tmp_path / "runtime", controlled_admission=False)


def test_real_post_creates_one_run_preserves_old_review_and_gets_observe_controlled_completion(
    tmp_path,
):
    with TestClient(reprocess_app(tmp_path / "runtime", controlled_admission=True)) as api:
        path, old, auth = prepare(api)
        before = api.get("/__reprocess/stats").json()
        accepted = api.post(path + "/runs", json={"expected_run_id": old}, headers=auth)
        assert accepted.status_code == 202 and accepted.json()["status"] == "queued"
        new = accepted.json()["latest_run_id"]
        assert new != old and accepted.json()["review"] is None
        latest = complete(api, path)
        assert latest["status"] == "succeeded" and latest["latest_run_id"] == new
        assert latest["review"]["revision"] == 1 and latest["review"]["review_status"] == "draft"
        assert all(not field["is_reviewed"] for field in latest["review"]["fields"].values())
        assert latest["run"]["metadata"]["ocr_executed"] is False
        previous = api.get(path, params={"run_id": old}).json()
        assert (
            previous["review"]["revision"] == 3
            and previous["review"]["review_status"] == "confirmed"
        )
        after = api.get("/__reprocess/stats").json()
        assert after["documents"] == before["documents"]
        assert after["runs"] == before["runs"] + 1
        assert after["events"] == before["events"] + 2
        assert after["revisions"] == before["revisions"] + 1
        assert after["posts"] == before["posts"] + 1
        assert after["controlled_admission"] and after["controlled_completion"]
        assert after["ocr_executed"] is False
        assert api.post("/__reprocess/cleanup").status_code == 200
        assert api.get("/api/v1/documents").json()["total"] == 11


def test_truncated_ack_happens_after_persistence_and_read_recovery_does_not_create_a_second_run(
    tmp_path,
):
    with TestClient(reprocess_app(tmp_path / "runtime", controlled_admission=True)) as api:
        path, old, auth = prepare(api)
        before = api.get("/__reprocess/stats").json()
        assert api.post("/__reprocess/truncate").status_code == 200
        ack = api.post(path + "/runs", json={"expected_run_id": old}, headers=auth)
        assert ack.status_code == 202 and ack.headers["x-controlled-fixture"].endswith("no-ocr")
        with pytest.raises(ValueError):
            ack.json()
        assert complete(api, path)["latest_run_id"] != old
        after = api.get("/__reprocess/stats").json()
        assert after["posts"] == before["posts"] + 1 and after["runs"] == before["runs"] + 1


def test_concurrent_expected_run_cas_accepts_exactly_one_request(tmp_path):
    with (
        TestClient(reprocess_app(tmp_path / "runtime", controlled_admission=True)) as api,
        ThreadPoolExecutor() as pool,
    ):
        path, old, auth = prepare(api)
        before = api.get("/__reprocess/stats").json()
        responses = [
            pool.submit(api.post, path + "/runs", json={"expected_run_id": old}, headers=auth)
            for _ in range(2)
        ]
        assert sorted(response.result(timeout=5).status_code for response in responses) == [
            202,
            409,
        ]
        latest = complete(api, path)
        assert latest["latest_run_id"] != old
        after = api.get("/__reprocess/stats").json()
        assert after["runs"] == before["runs"] + 1 and after["posts"] == before["posts"] + 2


def test_real_auth_csrf_readiness_and_failed_completion_remain_distinct(tmp_path):
    with TestClient(reprocess_app(tmp_path / "runtime", controlled_admission=True)) as api:
        path, old, auth = prepare(api)
        assert api.post(path + "/runs", json={"expected_run_id": old}).status_code == 403
        api.post("/__reprocess/not-ready")
        assert api.get("/api/v1/readiness").status_code == 503
        assert (
            api.post(path + "/runs", json={"expected_run_id": old}, headers=auth).status_code == 503
        )
        api.post("/__reprocess/ready")
        api.post("/__reprocess/failed")
        assert (
            api.post(path + "/runs", json={"expected_run_id": old}, headers=auth).status_code == 202
        )
        result = complete(api, path)
        assert result["status"] == "failed" and result["review"] is None
        assert result["run"]["error_code"] == "CONTROLLED_PROVIDER_FAILURE"
        login(api, "beta")
        assert (
            api.post(
                path + "/runs", json={"expected_run_id": old}, headers=headers(api)
            ).status_code
            == 404
        )


def test_held_ack_is_bounded_and_persisted_before_release(tmp_path):
    with (
        TestClient(reprocess_app(tmp_path / "runtime", controlled_admission=True)) as api,
        ThreadPoolExecutor() as pool,
    ):
        path, old, auth = prepare(api)
        before = api.get("/__reprocess/stats").json()
        api.post("/__reprocess/hold")
        pending = pool.submit(api.post, path + "/runs", json={"expected_run_id": old}, headers=auth)
        pause = Event()
        for _ in range(100):
            if api.get("/__reprocess/stats").json()["held"]:
                break
            pause.wait(0.01)
        state = api.get("/__reprocess/stats").json()
        assert state["held"] and state["runs"] == before["runs"] + 1 and not pending.done()
        api.post("/__reprocess/release")
        assert pending.result(timeout=5).status_code == 202
