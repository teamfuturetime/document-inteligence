"""Explicit loopback Google simulation: real auth/API/SQLite, NO Google or OCR calls."""

import argparse
import asyncio
import hashlib
import json
from contextlib import asynccontextmanager
from pathlib import Path
from unittest.mock import patch

import uvicorn
from android_session_server import proof_app
from document_pipeline.errors import PipelineError
from fastapi import HTTPException, Request
from fastapi.responses import JSONResponse
from pydantic import SecretStr

from docintel.adapters import gemini
from docintel.api.models import Capabilities
from docintel.domain.operations import Readiness

IMAGES = Path(__file__).resolve().parents[2] / "data/gemini-invoices/images"
HEADERS = {"X-Controlled-Fixture": "google227-no-google-no-ocr"}


def controlled_payload(sample, *, product_code="001"):
    """Deliberate fixed transport responses, selected by a test control, NOT OCR/gold."""
    data = dict.fromkeys(gemini.BASE + gemini.HEAD)
    rows = []
    for index in range(2 if sample == "HD10" else 1):
        row = dict.fromkeys(gemini.COLUMNS)
        row.update(
            product_code=product_code,
            product_name="Synthetic transport row",
            unit="mau",
            quantity="1.5" if sample == "HD04" else "1",
            unit_price="10000",
            discount_amount="1000" if index else "0",
            line_amount="15000" if sample == "HD04" else "9000" if index else "10000",
        )
        rows.append(row)
    subtotal = sum(int(row["line_amount"]) for row in rows)
    discount = 1000 if sample == "HD09" else 0
    tax = 900 if sample == "HD09" else 0
    data.update(
        invoice_number={"HD04": "00004", "HD09": "00009", "HD10": "00010"}[sample],
        invoice_date="20/12/2026",
        seller_name="Synthetic transport fixture",
        total_amount=str(subtotal - discount + tax),
        currency="VND",
        subtotal=str(subtotal),
        discount_amount=str(discount),
        tax_rate="10" if tax else "0",
        tax_amount=str(tax),
        tax_included="no",
        service_fee="0",
        items=rows,
    )
    return {
        "candidates": [{"finishReason": "STOP", "content": {"parts": [{"text": json.dumps(data)}]}}]
    }


def google_app(runtime: Path, *, controlled_google: bool):
    if not controlled_google:
        raise ValueError("Explicit controlled Google mode is required; never uses real keys")
    app = proof_app(runtime)
    original = app.router.lifespan_context
    state = {"sample": "HD04", "mode": "direct"}
    trace = {"posts": 0, "accepted": 0, "gets": 0, "provider_calls": 0}
    hashes = {
        name: hashlib.sha256((IMAGES / f"{name}.png").read_bytes()).hexdigest()
        for name in ("HD04", "HD09", "HD10")
    }

    def generate(settings, png):
        if not png.startswith(b"\x89PNG\r\n\x1a\n"):
            raise AssertionError("Controlled adapter expected normalized PNG")
        trace["provider_calls"] += 1
        if state["mode"] == "blocked":
            raise PipelineError("GEMINI_BLOCKED", "Controlled blocked response")
        if state["mode"] == "both-fail":
            raise PipelineError("GEMINI_TIMEOUT", "Controlled timeout response")
        if state["mode"] == "fallback" and settings.gemini_model == "gemini-controlled227":
            raise PipelineError("GEMINI_QUOTA", "Controlled quota response")
        code = (
            None
            if state["mode"] == "missing-codes"
            else ("999" if state["mode"] == "wrong-codes" else "001")
        )
        return controlled_payload(state["sample"], product_code=code)

    @asynccontextmanager
    async def lifespan(application):
        async with original(application):
            service = application.state.documents
            service.settings = service.settings.model_copy(
                update={
                    "gemini_enabled": True,
                    "gemini_model": "gemini-controlled227",
                    "gemini_models": ["gemini-controlled227", "gemma-4-31b-it"],
                    "gemini_fallback_model": "gemma-4-31b-it",
                    "gemini_api_key": SecretStr("SYNTHETIC_NEVER_USED"),
                }
            )
            # The source-less generic auth seeds are not part of this upload workflow.
            with service.repository.transaction(write=True) as connection:
                connection.execute("UPDATE runs SET status='failed',error_code='CONTROLLED_SEED'")
            # Patch the provider boundary for the whole lifespan; no network implementation runs.
            with patch.object(gemini, "generate", generate):
                yield

    app.router.lifespan_context = lifespan

    @app.middleware("http")
    async def controlled(request: Request, call_next):
        path = request.url.path
        if path == "/api/v1/readiness":
            value = Readiness(
                status="ready",
                app_version=app.version,
                lifecycle="running",
                database="ready",
                worker="ready",
                provider="ready",
                provider_mode="unconfigured",
                auth_mode="session",
            )
            return JSONResponse(value.model_dump(), headers=HEADERS)
        if path == "/api/v1/capabilities":
            value = Capabilities(
                provider_mode="unconfigured",
                ocr_ready=False,
                gemini_model="gemini-controlled227",
                gemini_error=None,
                supported_schemas=["hoa_don@1.0.0", "don_de_nghi@1.0.0", "hoa_don@2.0.0"],
                upload_media_types=["image/png", "image/jpeg"],
                features={
                    key: "implemented"
                    for key in ("upload", "extraction", "persistence", "review", "export")
                },
            )
            return JSONResponse(value.model_dump(), headers=HEADERS)
        if request.method == "POST" and path == "/api/v1/documents":
            data = await request.body()
            if hashlib.sha256(data).hexdigest() != hashes[state["sample"]]:
                return JSONResponse(
                    {"controlled_fixture": True, "error": "Use the selected synthetic PNG only"},
                    status_code=422,
                )
        writing = request.method == "POST" and (
            path == "/api/v1/documents" or path.endswith("/runs")
        )
        if writing:
            trace["posts"] += 1
        response = await call_next(request)
        if writing and response.status_code == 202:
            trace["accepted"] += 1
        parts = path.split("/")
        if (
            request.method == "GET"
            and response.status_code == 200
            and len(parts) == 5
            and parts[:4] == ["", "api", "v1", "documents"]
        ):
            trace["gets"] += 1
            await asyncio.to_thread(app.state.documents.process_next)
        response.headers.update(HEADERS)
        return response

    @app.get("/__google227/stats", include_in_schema=False)
    def stats():
        return {
            **trace,
            **state,
            "controlled_fixture": True,
            "google_executed": False,
            "ocr_executed": False,
        }

    @app.post("/__google227/config", include_in_schema=False)
    def configure(sample: str, mode: str = "direct"):
        if sample not in hashes or mode not in {
            "direct",
            "fallback",
            "both-fail",
            "blocked",
            "missing-codes",
            "wrong-codes",
        }:
            raise HTTPException(422)
        if mode in {"missing-codes", "wrong-codes"} and sample != "HD10":
            raise HTTPException(422)
        state.update(sample=sample, mode=mode)
        return {"controlled_fixture": True, **state}

    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", type=Path, required=True)
    parser.add_argument("--port", type=int, default=18187)
    parser.add_argument("--controlled-google", action="store_true", required=True)
    args = parser.parse_args()
    if args.runtime.exists():
        raise FileExistsError("Use a fresh disposable runtime")
    if not 1024 <= args.port <= 65535:
        raise ValueError("Use a nonprivileged loopback test port")
    uvicorn.run(
        google_app(args.runtime, controlled_google=args.controlled_google),
        host="127.0.0.1",
        port=args.port,
        access_log=False,
    )


if __name__ == "__main__":
    main()
