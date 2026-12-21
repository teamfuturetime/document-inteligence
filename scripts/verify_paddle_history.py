"""Verify a real Tesseract run remains readable in the opt-in Paddle profile."""

import json
from pathlib import Path
from tempfile import TemporaryDirectory

from docintel.api.app import create_app
from docintel.config import ROOT, Settings
from fastapi.testclient import TestClient
from verify_paddle_backend import check, wait_for_run


def main():
    with TemporaryDirectory(prefix="paddle-history-246-") as directory:
        settings = Settings(
            _env_file=None,
            runtime_dir=Path(directory),
            provider_mode="tesseract",
            gemini_enabled=False,
        )
        with TestClient(create_app(settings)) as api:
            created = check(
                api.post(
                    "/api/v1/documents",
                    params={
                        "document_type": "hoa_don",
                        "data_origin": "synthetic",
                        "filename": "HD09.png",
                    },
                    content=(
                        ROOT / "data/gemini-invoices/images/HD09.png"
                    ).read_bytes(),
                ),
                202,
            )
            old = wait_for_run(api, created["document_id"])
            assert old["run"]["status"] == "succeeded"
            assert old["run"]["metadata"]["engine_version"].startswith("5.")
        with TestClient(
            create_app(settings.model_copy(update={"provider_mode": "paddleocr"}))
        ) as api:
            current = check(api.get(f"/api/v1/documents/{created['document_id']}"))
            assert current["run"] == old["run"]
            assert current["review"] == old["review"]
    print(json.dumps({"status": "passed", "historical_engine": "tesseract"}))


if __name__ == "__main__":
    main()
