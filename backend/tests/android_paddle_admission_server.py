"""Explicit Local Paddle admission simulation: real HTTP/auth/CAS/SQLite, NO OCR."""

import argparse
import json
from contextlib import asynccontextmanager
from pathlib import Path

import uvicorn
from android_reprocess_server import reprocess_app
from fastapi import HTTPException, Request
from fastapi.responses import JSONResponse
from pydantic import ValidationError

from docintel.api.models import Capabilities
from docintel.domain.operations import Readiness

HEADERS = {"X-Controlled-Fixture": "paddle285-controlled-admission-no-ocr"}


def paddle_admission_app(runtime: Path, *, controlled_paddle: bool):
    if not controlled_paddle:
        raise ValueError("Explicit controlled Paddle admission is required; never starts OCR")
    app = reprocess_app(runtime, controlled_admission=True)
    original = app.router.lifespan_context
    profile = Capabilities(
        provider_mode="paddleocr",
        ocr_ready=True,
        gemini_error="GEMINI_DISABLED",
        upload_media_types=["image/png", "image/jpeg", "application/pdf"],
        supported_schemas=["hoa_don@1.0.0"],
        features={key: "implemented" for key in ("ocr", "extraction", "persistence")},
    )
    trace = {"upload_posts": 0, "upload_acks": 0, "document_gets": 0}

    @asynccontextmanager
    async def lifespan(application):
        async with original(application):
            # The inherited fixture disabled workers and installed controlled ensure_ready.
            # Changing this instance-only setting exercises the real Local route/schema
            # checks without constructing a Paddle runtime, loading assets or calling OCR.
            service = application.state.documents
            service.settings = service.settings.model_copy(update={"provider_mode": "paddleocr"})
            yield

    app.router.lifespan_context = lifespan

    @app.middleware("http")
    async def controlled_profile(request: Request, call_next):
        path = request.url.path
        if request.method == "POST" and path == "/api/v1/documents":
            trace["upload_posts"] += 1
        elif request.method == "GET" and path.startswith("/api/v1/documents/"):
            trace["document_gets"] += 1
        response = await call_next(request)
        if request.method == "POST" and path == "/api/v1/documents" and response.status_code == 202:
            trace["upload_acks"] += 1
        if request.method != "GET" or path not in {"/api/v1/readiness", "/api/v1/capabilities"}:
            return response
        body = json.loads(b"".join([chunk async for chunk in response.body_iterator]))
        if path.endswith("/readiness"):
            body["provider_mode"] = profile.provider_mode
            value = Readiness.model_validate(body)
        else:
            value = profile.model_copy(update={"ocr_ready": body["ocr_ready"]})
        return JSONResponse(value.model_dump(mode="json"), response.status_code, headers=HEADERS)

    @app.post("/__paddle/profile", include_in_schema=False)
    async def configure(request: Request):
        nonlocal profile
        change = await request.json()
        allowed = {
            "provider_mode",
            "max_upload_bytes",
            "upload_media_types",
            "supported_schemas",
            "features",
        }
        if not isinstance(change, dict) or not set(change) <= allowed:
            raise HTTPException(422, "Unsupported controlled fixture field")
        try:
            updated = Capabilities.model_validate(profile.model_dump() | change, strict=True)
            if updated.max_upload_bytes <= 0:
                raise ValueError("Nonpositive input budget")
        except (ValidationError, ValueError) as error:
            raise HTTPException(422, "Invalid controlled capabilities") from error
        app.state.documents.settings = app.state.documents.settings.model_copy(
            update={
                "provider_mode": updated.provider_mode,
                "max_upload_bytes": updated.max_upload_bytes,
            }
        )
        profile = updated
        return {"controlled_fixture": True, "ocr_executed": False}

    @app.get("/__paddle/stats", include_in_schema=False)
    async def statistics():
        return {
            **trace,
            "profile": profile.provider_mode,
            "ocr_executed": False,
            "google_executed": False,
        }

    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", type=Path, required=True)
    parser.add_argument("--port", type=int, required=True)
    parser.add_argument("--controlled-paddle", action="store_true")
    args = parser.parse_args()
    if args.runtime.exists():
        raise FileExistsError("Use a fresh disposable runtime")
    if not 1024 <= args.port <= 65535:
        raise ValueError("Use a nonprivileged loopback port")
    uvicorn.run(
        paddle_admission_app(args.runtime, controlled_paddle=args.controlled_paddle),
        host="127.0.0.1",
        port=args.port,
        access_log=False,
    )


if __name__ == "__main__":
    main()
