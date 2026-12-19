import io
import json

from fastapi.testclient import TestClient
from PIL import Image

from docintel.adapters import gemini
from docintel.api.app import create_app
from docintel.config import Settings


def test_consent_to_confirmed_export(monkeypatch, tmp_path):
    calls = []

    def mock(settings, png):
        calls.append(settings.gemini_model)
        assert png.startswith(b"\x89PNG")
        row = dict.fromkeys(gemini.COLUMNS)
        row.update(
            product_code="001",
            product_name="Mẫu",
            quantity="1,5",
            unit_price="10.000",
            discount_amount="0",
            line_amount="15.000",
        )
        data = dict.fromkeys(gemini.BASE + gemini.HEAD)
        data.update(
            invoice_number="0004",
            seller_name="Mẫu",
            invoice_date="12/12/2026",
            total_amount="30.000",
            currency="VND",
            items=[row, row],
        )
        return {
            "candidates": [
                {"finishReason": "STOP", "content": {"parts": [{"text": json.dumps(data)}]}}
            ]
        }

    monkeypatch.setattr(gemini, "generate", mock)
    settings = Settings(
        _env_file=None,
        runtime_dir=tmp_path,
        gemini_enabled=True,
        gemini_model="gemini-test",
        gemini_models=["gemini-test"],
        gemini_api_key="sentinel",
    )
    stream = io.BytesIO()
    Image.new("RGB", (600, 500), "white").save(stream, "JPEG")
    path = "/api/v1/documents"
    query = "?document_type=hoa_don&data_origin=synthetic&provider=gemini"
    with TestClient(create_app(settings, start_worker=False)) as api:

        def upload(extra=""):
            return api.post(
                path + query + extra,
                content=stream.getvalue(),
                headers={"Content-Type": "application/octet-stream", "Idempotency-Key": "run1"},
            )

        assert upload().status_code == 422
        result = upload("&send_to_google=true")
        assert result.status_code == 202, result.text
        doc = result.json()
        service = api.app.state.documents
        assert upload().status_code == 422
        assert upload("&send_to_google=true").json()["document_id"] == doc["document_id"]
        assert (
            api.post(
                path + query.split("&provider")[0],
                content=stream.getvalue(),
                headers={"Content-Type": "application/octet-stream", "Idempotency-Key": "run1"},
            ).status_code
            == 409
        )
        assert service.process_next()
        assert calls == ["gemini-test"]
        url = path + "/" + doc["document_id"]
        doc = api.get(url).json()
        assert doc["status"] == "succeeded", doc["run"]["error_code"]
        assert doc["run"]["metadata"]["provider"] == "gemini"
        edits = doc["review"]["invoice_edits"]
        edits["rows"][1]["cells"]["product_code"] = {"is_reviewed": True, "reviewed_value": None}
        request = {"run_id": doc["latest_run_id"], "expected_revision": 1}
        save = api.put(url + "/review", json={**request, "fields": {}, "invoice_edits": edits})
        assert save.status_code == 200, save.text
        assert api.get(url).json()["review"]["invoice_edits"] == edits
        assert api.post(url + "/confirm", json=request).status_code == 409
        request["expected_revision"] = 2
        assert api.post(url + "/confirm", json=request).status_code == 200
        export = api.get(
            url + "/export", params={"run_id": request["run_id"], "revision": 2}
        ).json()
        assert export["schema_version"] == "2.0.0"
        assert [r["product_code"] for r in export["data"]["items"]] == ["001", None]
        assert export["data"]["items"][1]["quantity"] == "1.5"
        assert "sentinel" not in api.get(url + "/history").text
