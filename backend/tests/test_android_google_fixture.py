"""Protocol evidence only. All provider responses are explicitly controlled, not OCR results."""

import pytest
from android_google_server import IMAGES, google_app
from android_session_server import SYNTHETIC_PASSWORD
from fastapi.testclient import TestClient


def test_requires_explicit_simulation(tmp_path):
    with pytest.raises(ValueError):
        google_app(tmp_path, controlled_google=False)


@pytest.mark.parametrize("sample", ["HD04", "HD09", "HD10"])
def test_real_api_session_upload_and_typed_table_with_controlled_provider(tmp_path, sample):
    with TestClient(google_app(tmp_path, controlled_google=True)) as api:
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
        assert api.post(f"/__google227/config?sample={sample}").status_code == 200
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
        assert detail["run"]["metadata"]["model"] == "gemini-controlled227"
        stats = api.get("/__google227/stats").json()
        assert stats["posts"] == stats["accepted"] == stats["provider_calls"] == 1
        assert stats["google_executed"] is False
        assert stats["ocr_executed"] is False
