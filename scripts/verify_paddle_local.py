"""Native Paddle modal smoke through the backend with a disposable SQLite runtime."""

import json
from pathlib import Path
from tempfile import TemporaryDirectory

from docintel.api.app import create_app
from docintel.config import ROOT, Settings
from fastapi.testclient import TestClient


def main():
    with TemporaryDirectory(dir=ROOT / "runtime", prefix="paddle-242-") as directory:
        settings = Settings(
            _env_file=None,
            runtime_dir=Path(directory),
            provider_mode="paddleocr",
            gemini_enabled=False,
        )
        app = create_app(settings, start_worker=False)
        with TestClient(app) as client:
            capabilities = client.get("/api/v1/capabilities").json()
            assert capabilities["provider_mode"] == "paddleocr"
            assert capabilities["ocr_ready"]
            response = client.post(
                "/api/v1/documents",
                params={
                    "document_type": "hoa_don",
                    "data_origin": "synthetic",
                    "filename": "HD09.png",
                },
                content=(ROOT / "data/gemini-invoices/images/HD09.png").read_bytes(),
            )
            assert response.status_code == 202, response.text
            document_id = response.json()["document_id"]
            assert app.state.documents.process_next()
            detail = client.get(f"/api/v1/documents/{document_id}").json()
            run = detail["run"]
            assert run["status"] == "succeeded", run.get("error_code")
            assert run["metadata"]["engine"] == "paddleocr"
        with TestClient(
            create_app(
                settings.model_copy(update={"provider_mode": "tesseract"}),
                start_worker=False,
            )
        ) as client:
            historical = client.get(f"/api/v1/documents/{document_id}").json()
            assert historical["run"]["metadata"]["engine"] == "paddleocr"
        print(
            json.dumps(
                {
                    "status": "passed",
                    "actual_engine": run["metadata"]["engine"],
                    "historical_engine": historical["run"]["metadata"]["engine"],
                }
            )
        )


if __name__ == "__main__":
    main()
