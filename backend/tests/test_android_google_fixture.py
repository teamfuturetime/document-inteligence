"""Protocol evidence only. All provider responses are explicitly controlled, not OCR results."""

import json

import pytest
from android_google_server import IMAGES, google_app
from android_session_server import SYNTHETIC_PASSWORD
from fastapi.testclient import TestClient


def test_requires_explicit_simulation(tmp_path):
    with pytest.raises(ValueError):
        google_app(tmp_path, controlled_google=False)


@pytest.mark.parametrize(
    "sample,mode,codes",
    [
        ("HD04", "direct", ["001"]),
        ("HD09", "direct", ["001"]),
        ("HD10", "direct", ["001", "001"]),
        ("HD10", "missing-codes", [None, None]),
        ("HD10", "wrong-codes", ["999", "999"]),
    ],
)
def test_real_api_session_upload_and_typed_table_with_controlled_provider(
    tmp_path, sample, mode, codes
):
    app = google_app(tmp_path, controlled_google=True)
    with TestClient(app) as api:
        login = api.post(
            "/api/v1/auth/login",
            json={"username": "alpha", "password": SYNTHETIC_PASSWORD},
            headers={"Origin": "http://localhost:5173", "X-Requested-With": "docintel"},
        )
        assert login.status_code == 200
        headers = {
            "Origin": "http://localhost:5173",
            "X-Requested-With": "docintel",
            "X-CSRF-Token": login.json()["csrf_token"],
            "Content-Type": "image/png",
            "Idempotency-Key": sample,
        }
        assert api.post(f"/__google227/config?sample={sample}&mode={mode}").status_code == 200
        response = api.post(
            "/api/v1/documents?document_type=hoa_don&data_origin=synthetic&provider=gemini&send_to_google=true",
            content=(IMAGES / f"{sample}.png").read_bytes(),
            headers=headers,
        )
        assert response.status_code == 202, response.text
        url = "/api/v1/documents/" + response.json()["document_id"]
        api.get(url)
        detail = api.get(url).json()
        assert detail["status"] == "succeeded", detail["run"]["error_code"]
        assert len(detail["run"]["invoice"]["rows"]) == (2 if sample == "HD10" else 1)
        rows = detail["run"]["invoice"]["rows"]
        assert [row["cells"]["product_code"]["raw_value"] for row in rows] == codes
        assert [row["cells"]["product_code"]["normalized_value"] for row in rows] == codes
        with app.state.documents.repository.transaction() as connection:
            stored = connection.execute(
                "SELECT result_json FROM runs WHERE run_id=?", (detail["run"]["run_id"],)
            ).fetchone()[0]
        persisted = json.loads(stored)["invoice"]["rows"]
        assert [row["cells"]["product_code"]["normalized_value"] for row in persisted] == codes
        assert detail["run"]["metadata"]["model"] == "gemini-controlled227"
        stats = api.get("/__google227/stats").json()
        assert stats["posts"] == stats["accepted"] == stats["provider_calls"] == 1
        assert stats["google_executed"] is False
        assert stats["ocr_executed"] is False


def test_hd10_code_mutations_cannot_be_selected_for_other_samples(tmp_path):
    with TestClient(google_app(tmp_path, controlled_google=True)) as api:
        for sample in ("HD04", "HD09"):
            for mode in ("missing-codes", "wrong-codes"):
                assert (
                    api.post(f"/__google227/config?sample={sample}&mode={mode}").status_code == 422
                )
