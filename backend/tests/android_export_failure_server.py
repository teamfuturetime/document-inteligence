"""Explicit export failure windows over real auth/SQLite; synthetic/noOCR only."""

import argparse
import json
import re
from pathlib import Path

import uvicorn
from android_invoice_export_server import export_app
from fastapi import HTTPException, Request
from fastapi.responses import JSONResponse


def export_failure_app(runtime: Path, *, controlled_failures: bool):
    if not controlled_failures:
        raise ValueError("Explicit controlled export failures required")
    app = export_app(runtime)
    state = {"fault": "none", "export_attempts": 0, "detail_attempts": 0}
    headers = {"X-Controlled-Fixture": "export287-no-ocr"}

    @app.post("/__export287/fault", include_in_schema=False)
    async def arm(request: Request):
        try:
            fault = await request.json()
        except (ValueError, UnicodeError) as failure:
            raise HTTPException(422) from failure
        if not isinstance(fault, str) or fault not in {
            "none",
            "download",
            "contract",
            "post-download",
            "post-contract",
        }:
            raise HTTPException(422)
        state["fault"] = fault
        return {"controlled_fixture": True, "ocr_executed": False}

    @app.get("/__export287/stats", include_in_schema=False)
    async def stats():
        return {**state, "controlled_fixture": True, "ocr_executed": False}

    @app.middleware("http")
    async def inject(request: Request, call_next):
        path = request.url.path
        export = request.method == "GET" and re.fullmatch(
            r"/api/v1/documents/[0-9a-f]{32}/export", path
        )
        detail = request.method == "GET" and re.fullmatch(r"/api/v1/documents/[0-9a-f]{32}", path)
        if export:
            state["export_attempts"] += 1
        if detail:
            state["detail_attempts"] += 1
        fault = state["fault"]
        if (export and fault == "download") or (detail and fault == "post-download"):
            state["fault"] = "none"
            return JSONResponse(
                {"error": {"code": "CONTROLLED_UNAVAILABLE", "message": "Synthetic failure"}},
                503,
                headers=headers,
            )
        if detail and fault == "post-contract":
            state["fault"] = "none"
            return JSONResponse({"controlled_invalid_detail": True}, headers=headers)
        response = await call_next(request)
        if export and fault == "contract" and response.status_code == 200:
            state["fault"] = "none"
            value = json.loads(b"".join([chunk async for chunk in response.body_iterator]))
            value["revision"] += 1
            return JSONResponse(value, headers=headers)
        return response

    return app


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", type=Path, required=True)
    parser.add_argument("--port", type=int, required=True)
    parser.add_argument("--controlled-failures", action="store_true")
    args = parser.parse_args()
    if args.runtime.exists() or not 1024 <= args.port <= 65535:
        raise ValueError("Use a fresh runtime and nonprivileged loopback port")
    uvicorn.run(
        export_failure_app(args.runtime, controlled_failures=args.controlled_failures),
        host="127.0.0.1",
        port=args.port,
        access_log=False,
    )
