from android_engine_history_server import engine_history_app
from android_invoice_server import INVOICE_ID
from android_library_server import CONFIRMED_ID
from fastapi.testclient import TestClient
from test_android_library_fixture import login

from docintel.domain.documents import DocumentDetail


def test_engine_history_is_explicit_synthetic_metadata_with_unchanged_read_counters(tmp_path):
    with TestClient(engine_history_app(tmp_path / "runtime")) as api:
        assert api.app.state.documents.settings.provider_mode == "unconfigured"
        assert not api.app.state.documents.settings.gemini_enabled
        login(api, "alpha")
        before = api.get("/__library/stats").json()
        for document, engine in ((CONFIRMED_ID, "tesseract"), (INVOICE_ID, "paddleocr")):
            detail = DocumentDetail.model_validate_json(
                api.get(f"/api/v1/documents/{document}").content
            )
            assert detail.run.metadata["engine"] == engine
        history = api.get(f"/api/v1/documents/{INVOICE_ID}/history").json()["runs"]
        assert len(history) == 4
        assert (
            next(r for r in history if r["run_id"] == "7" * 32)["metadata"]["engine"] == "tesseract"
        )
        queued = next(r for r in history if r["status"] == "queued")
        assert queued["metadata"] == {
            "local_engine": "paddleocr",
            "controlled_fixture": True,
            "ocr_executed": False,
        }
        assert api.get("/__library/stats").json() == before
        assert not before["ocr_executed"]
        login(api, "beta")
        assert api.get(f"/api/v1/documents/{INVOICE_ID}/history").status_code == 404
