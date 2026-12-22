import pytest
from android_export_failure_server import export_failure_app
from fastapi.testclient import TestClient
from test_android_library_fixture import login


@pytest.mark.parametrize("fault", ["download", "contract"])
def test_one_controlled_download_failure_never_rewrites_snapshot_or_replays(tmp_path, fault):
    with TestClient(export_failure_app(tmp_path / "runtime", controlled_failures=True)) as api:
        login(api, "alpha")
        path = "/api/v1/documents/" + "8" * 32
        base = api.get(path).json()
        before = api.get("/__invoice219/stats").json()
        assert api.post("/__export287/fault", json=fault).status_code == 200
        response = api.get(
            path + "/export",
            params={"run_id": base["latest_run_id"], "revision": base["review"]["revision"]},
        )
        assert response.headers["x-controlled-fixture"] == "export287-no-ocr"
        if fault == "download":
            assert response.status_code == 503
        else:
            assert response.status_code == 200
            assert response.json()["revision"] == base["review"]["revision"] + 1
        after = api.get("/__invoice219/stats").json()
        assert after["export_gets"] == before["export_gets"] + (fault == "contract")
        assert after["export_events"] == before["export_events"] + (fault == "contract")
        assert api.get(path).json()["review"] == base["review"]
        assert api.get("/__export287/stats").json()["export_attempts"] == 1
        assert api.app.state.documents.settings.provider_mode == "unconfigured"
        assert not api.app.state.documents.settings.gemini_enabled


@pytest.mark.parametrize("fault,status", [("post-download", 503), ("post-contract", 200)])
def test_detail_fault_is_one_shot_and_does_not_create_an_export(tmp_path, fault, status):
    with TestClient(export_failure_app(tmp_path / "runtime", controlled_failures=True)) as api:
        login(api, "alpha")
        path = "/api/v1/documents/" + "8" * 32
        api.post("/__export287/fault", json=fault)
        assert api.get(path).status_code == status
        assert api.get(path).json()["document_id"] == "8" * 32
        assert api.get("/__invoice219/stats").json()["export_gets"] == 0


def test_fixture_requires_opt_in_and_rejects_invalid_controls(tmp_path):
    with pytest.raises(ValueError, match="Explicit controlled"):
        export_failure_app(tmp_path / "off", controlled_failures=False)
    with TestClient(export_failure_app(tmp_path / "runtime", controlled_failures=True)) as api:
        for value in ([], {}, None, 4, "unknown"):
            assert api.post("/__export287/fault", json=value).status_code in (400, 422)
