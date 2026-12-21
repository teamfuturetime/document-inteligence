"""Controlled Paddle operational responses over real session/SQLite; never runs OCR."""

import argparse
from pathlib import Path

import uvicorn
from android_invoice_server import invoice_app
from fastapi import Request
from fastapi.responses import JSONResponse

from docintel import __version__
from docintel.api.models import Capabilities
from docintel.domain.operations import Readiness

CONTROLLED_HEADERS = {"X-Controlled-Fixture": "paddle283-no-paddle-no-ocr"}


def paddle_profile_app(runtime: Path, *, ready: bool = True):
    # Reuse the real owner-scoped v1/v2 seeds. The underlying provider remains
    # unconfigured; only these public operational responses are controlled.
    app = invoice_app(runtime)
    readiness = Readiness(
        status="ready" if ready else "not_ready",
        app_version=__version__,
        lifecycle="running",
        database="ready",
        worker="ready",
        provider="ready" if ready else "unavailable",
        provider_mode="paddleocr",
        auth_mode="session",
    )
    capabilities = Capabilities(
        provider_mode="paddleocr",
        ocr_ready=ready,
        gemini_error="GEMINI_DISABLED",
        upload_media_types=["image/png", "image/jpeg", "application/pdf"],
        supported_schemas=["hoa_don@1.0.0"],
        features={"ocr": "implemented", "extraction": "implemented", "persistence": "implemented"},
    )

    @app.middleware("http")
    async def operational_profile(request: Request, call_next):
        if request.method == "GET" and request.url.path == "/api/v1/readiness":
            return JSONResponse(
                readiness.model_dump(mode="json"),
                status_code=200 if ready else 503,
                headers=CONTROLLED_HEADERS,
            )
        if request.method == "GET" and request.url.path == "/api/v1/capabilities":
            return JSONResponse(capabilities.model_dump(mode="json"), headers=CONTROLLED_HEADERS)
        return await call_next(request)

    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", type=Path, required=True)
    parser.add_argument("--port", type=int, required=True)
    parser.add_argument("--not-ready", action="store_true")
    args = parser.parse_args()
    if args.runtime.exists():
        raise FileExistsError("Use a fresh disposable runtime")
    if not 1024 <= args.port <= 65535:
        raise ValueError("Use a nonprivileged loopback port")
    uvicorn.run(
        paddle_profile_app(args.runtime, ready=not args.not_ready),
        host="127.0.0.1",
        port=args.port,
        access_log=False,
    )


if __name__ == "__main__":
    main()
