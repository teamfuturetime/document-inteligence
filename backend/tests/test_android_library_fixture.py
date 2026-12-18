from android_library_server import CONFIRMED_ID, library_app
from android_session_server import DOCUMENTS, SYNTHETIC_PASSWORD
from fastapi.testclient import TestClient


def login(api, name):
    result = api.post(
        "/api/v1/auth/login",
        json={"username": name, "password": SYNTHETIC_PASSWORD},
        headers={"Origin": "http://localhost:5173", "X-Requested-With": "docintel"},
    )
    assert result.status_code == 200


def test_library_fixture_has_two_pages_and_an_explicitly_seeded_confirmed_document(tmp_path):
    with TestClient(library_app(tmp_path / "runtime")) as api:
        login(api, "alpha")
        before = api.get("/__library/stats").json()
        first = api.get("/api/v1/documents?limit=10&offset=0").json()
        last = api.get("/api/v1/documents?limit=10&offset=10").json()
        assert first["total"] == last["total"] == 11
        assert len(first["items"]) == 10 and len(last["items"]) == 1
        assert CONFIRMED_ID not in {item["document_id"] for item in first["items"]}
        assert last["items"][0]["document_id"] == CONFIRMED_ID
        detail = api.get(f"/api/v1/documents/{CONFIRMED_ID}").json()
        assert detail["review"]["review_status"] == "confirmed"
        assert detail["review"]["revision"] == 3
        assert detail["review"]["effective_data"]["total_amount"] == 0
        assert detail["review"]["validation_issues"] == []
        assert detail["run"]["metadata"] == {"controlled_fixture": True, "ocr_executed": False}
        assert api.get("/__library/stats").json() == before
        assert before["document_writes"] == 0


def test_library_fixture_preserves_owner_boundaries_for_pages_and_known_ids(tmp_path):
    with TestClient(library_app(tmp_path / "runtime")) as api:
        login(api, "beta")
        page = api.get("/api/v1/documents?limit=10&offset=0").json()
        assert page["total"] == 1 and page["items"][0]["document_id"] == DOCUMENTS["beta"]
        assert api.get(f"/api/v1/documents/{CONFIRMED_ID}").status_code == 404
