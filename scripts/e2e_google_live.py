"""Loopback smoke test using a single pinned synthetic receipt and disposable storage."""

import hashlib
import tempfile
from pathlib import Path
from unittest.mock import patch

import uvicorn
from docintel.api.app import create_app
from docintel.config import Settings
from docintel.services.documents import DocumentService
from document_pipeline.errors import PipelineError

HD10 = "aca2d63182e19486029d340e2351e362d4ad5a13abb79c0a2d13b6eca5ca3a49"


def main():
    original = DocumentService.upload
    used = False

    def synthetic_only(service, data, *args, **kwargs):
        nonlocal used
        if used or hashlib.sha256(data).hexdigest() != HD10:
            raise PipelineError(
                "INVALID_DOCUMENT", "Only the pinned HD10 file is accepted."
            )
        used = True
        return original(service, data, *args, **kwargs)

    with (
        tempfile.TemporaryDirectory() as folder,
        patch.object(DocumentService, "upload", synthetic_only),
    ):
        settings = Settings(
            runtime_dir=Path(folder),
            provider_mode="unconfigured",
            auth_mode="local",
            cors_origins=["http://127.0.0.1:15173"],
        )
        if settings.gemini_error:
            raise SystemExit(settings.gemini_error)
        uvicorn.run(
            create_app(settings), host="127.0.0.1", port=18811, log_level="warning"
        )


if __name__ == "__main__":
    main()
