"""Loopback proof: real API/CAS/auth/SQLite; controlled admission/completion, NO OCR."""

import argparse
import asyncio
import json
from contextlib import asynccontextmanager
from datetime import UTC, datetime
from pathlib import Path
from uuid import uuid4

import uvicorn
from android_library_server import CONFIRMED_ID, VALUES, library_app
from fastapi import HTTPException, Request
from fastapi.responses import JSONResponse, Response

from docintel.api.models import Capabilities
from docintel.domain.documents import DEFINITIONS, ProductPrediction, ProductRun
from docintel.domain.models import Confidence
from docintel.domain.operations import Readiness
from docintel.services.documents import ProductError, event

HEADERS = {"X-Controlled-Fixture": "reprocess-admission-completion-no-ocr"}


def machine(run_id, created, status="succeeded"):
    return ProductRun(
        run_id=run_id,
        status=status,
        created_at=datetime.fromisoformat(created),
        finished_at=datetime.now(UTC),
        error_code=None if status == "succeeded" else "CONTROLLED_PROVIDER_FAILURE",
        fields=[
            ProductPrediction(
                field_id=field.field_id,
                raw_value=str(VALUES[field.field_id]),
                normalized_value=VALUES[field.field_id],
                observation="found",
                evidence_span_ids=[],
                confidence=Confidence(),
            )
            for field in DEFINITIONS["hoa_don"]
        ]
        if status == "succeeded"
        else [],
        metadata={"controlled_fixture": True, "ocr_executed": False},
    )


def reprocess_app(runtime: Path, *, controlled_admission: bool):
    if not controlled_admission:
        raise ValueError(
            "Explicit controlled admission/completion is required for this test fixture"
        )
    app = library_app(runtime)
    original = app.router.lifespan_context
    state = {"ready": True, "completion": True, "finish": "succeeded", "ack": None, "held": False}
    clones = set()
    polls = {}
    trace = {"posts": 0, "gets": 0}
    released = asyncio.Event()

    @asynccontextmanager
    async def lifespan(application):
        async with original(application):
            # Instance-only fixture seam; for_owner copies the service including this callable.
            # No production provider/settings/readiness behavior is changed.
            def controlled_ready():
                if not state["ready"]:
                    raise ProductError(
                        503, "PROVIDER_UNAVAILABLE", "Explicit controlled unready fixture"
                    )

            application.state.documents.ensure_ready = controlled_ready
            # Library seed already has queued/running examples. Use a valid fixture-only
            # queue bound so they do not exhaust the production default of five slots.
            application.state.documents.settings = application.state.documents.settings.model_copy(
                update={"max_pending_runs": 20}
            )
            yield

    app.router.lifespan_context = lifespan

    def settle(document_id):
        if not state["completion"]:
            return
        with app.state.documents.repository.transaction(write=True) as connection:
            row = connection.execute(
                "SELECT r.* FROM runs r JOIN documents d ON r.run_id=d.latest_run_id "
                "WHERE d.document_id=?",
                (document_id,),
            ).fetchone()
            if row["status"] not in {"queued", "running"}:
                return
            polls[document_id] = polls.get(document_id, 0) + 1
            if polls[document_id] < 2:
                return
            result = machine(row["run_id"], row["created_at"], state["finish"])
            connection.execute(
                "UPDATE runs SET status=?,finished_at=?,error_code=?,result_json=? WHERE run_id=?",
                (
                    result.status,
                    result.finished_at.isoformat(),
                    result.error_code,
                    result.model_dump_json(),
                    result.run_id,
                ),
            )
            if result.status == "succeeded":
                fields = {
                    field.field_id: {"is_reviewed": False, "reviewed_value": None}
                    for field in DEFINITIONS["hoa_don"]
                }
                connection.execute(
                    "INSERT INTO revisions VALUES(?,1,'draft',?,?)",
                    (result.run_id, json.dumps(fields), result.finished_at.isoformat()),
                )
            event(
                connection,
                document_id,
                result.run_id,
                1 if result.status == "succeeded" else None,
                "processed" if result.status == "succeeded" else "processing_failed",
                {"controlled_fixture": True, "ocr_executed": False},
            )

    @app.middleware("http")
    async def controlled(request: Request, call_next):
        path = request.url.path
        if path == "/api/v1/readiness":
            result = Readiness(
                status="ready" if state["ready"] else "not_ready",
                app_version=app.version,
                lifecycle="running",
                database="ready",
                worker="ready",
                provider="ready" if state["ready"] else "unavailable",
                provider_mode="tesseract",
                auth_mode="session",
            )
            return JSONResponse(
                result.model_dump(), status_code=200 if state["ready"] else 503, headers=HEADERS
            )
        if path == "/api/v1/capabilities":
            result = Capabilities(
                provider_mode="tesseract",
                ocr_ready=state["ready"],
                upload_media_types=["image/png", "image/jpeg", "application/pdf"],
                supported_schemas=["hoa_don@1.0.0", "don_de_nghi@1.0.0"],
                features={key: "implemented" for key in ("ocr", "extraction", "persistence")},
            )
            return JSONResponse(result.model_dump(), headers=HEADERS)
        parts = path.split("/")
        if request.method != "POST" or not path.endswith("/runs"):
            response = await call_next(request)
            if (
                request.method == "GET"
                and response.status_code == 200
                and len(parts) == 5
                and parts[:4] == ["", "api", "v1", "documents"]
                and parts[4] in clones
            ):
                trace["gets"] += 1
                settle(parts[4])  # Only after real owner/auth checks; next GET observes completion.
            return response
        trace["posts"] += 1
        mode = state["ack"]
        state["ack"] = None
        response = await call_next(request)  # Real product transaction/CAS/auth/CSRF.
        if response.status_code == 202 and mode == "truncate":
            async for _ in response.body_iterator:
                pass
            return Response(
                b'{"controlled_truncated_ack":',
                status_code=202,
                media_type="application/json",
                headers=HEADERS,
            )
        if response.status_code == 202 and mode == "hold":
            state["held"] = True
            try:
                await asyncio.wait_for(released.wait(), timeout=10)
            except TimeoutError:
                pass
            finally:
                state["held"] = False
        return response

    @app.get("/__reprocess/stats", include_in_schema=False)
    async def statistics():
        with app.state.documents.repository.transaction() as connection:
            counts = {
                name: connection.execute(f"SELECT count(*) FROM {name}").fetchone()[0]
                for name in ("documents", "runs", "revisions", "events")
            }
        return {
            **counts,
            **trace,
            **state,
            "document_writes": app.state.library_writes,
            "controlled_admission": True,
            "controlled_completion": True,
            "ocr_executed": False,
        }

    @app.post("/__reprocess/new", include_in_schema=False)
    async def clone():
        document_id, run_id = uuid4().hex, uuid4().hex
        created = datetime.now(UTC).isoformat()
        owner = app.state.auth.identities.user("alpha")["user_id"]
        with app.state.documents.repository.transaction(write=True) as connection:
            source = connection.execute(
                "SELECT * FROM documents WHERE document_id=?", (CONFIRMED_ID,)
            ).fetchone()
            connection.execute(
                "INSERT INTO documents(document_id,document_type,filename,data_origin,input_sha256,"
                "image_width,image_height,created_at,latest_run_id,owner_id) "
                "VALUES(?,?,?,?,?,?,?,?,?,?)",
                (
                    document_id,
                    "hoa_don",
                    "controlled-reprocess.png",
                    "synthetic",
                    source["input_sha256"],
                    120,
                    80,
                    created,
                    run_id,
                    owner,
                ),
            )
            result = machine(run_id, created)
            connection.execute(
                "INSERT INTO runs(run_id,document_id,status,created_at,result_json) "
                "VALUES(?,?,'succeeded',?,?)",
                (run_id, document_id, created, result.model_dump_json()),
            )
            fields = {
                key: {"is_reviewed": True, "reviewed_value": value} for key, value in VALUES.items()
            }
            connection.execute(
                "INSERT INTO revisions VALUES(?,3,'confirmed',?,?)",
                (run_id, json.dumps(fields), created),
            )
        data = app.state.documents.storage.path(CONFIRMED_ID, "source").read_bytes()
        for kind in ("source", "preview"):
            app.state.documents.storage.write(document_id, kind, data)
        clones.add(document_id)
        polls[document_id] = 0
        return {"document_id": document_id, "run_id": run_id, "controlled_fixture": True}

    @app.post("/__reprocess/{operation}", include_in_schema=False)
    async def control(operation: str):
        if operation == "cleanup":
            released.set()
            with app.state.documents.repository.transaction(write=True) as connection:
                for document_id in clones:
                    connection.execute("DELETE FROM events WHERE document_id=?", (document_id,))
                    connection.execute(
                        "DELETE FROM revisions WHERE run_id IN "
                        "(SELECT run_id FROM runs WHERE document_id=?)",
                        (document_id,),
                    )
                    connection.execute("DELETE FROM runs WHERE document_id=?", (document_id,))
                    connection.execute("DELETE FROM documents WHERE document_id=?", (document_id,))
            clones.clear()
            polls.clear()
            state.update(ready=True, completion=True, finish="succeeded", ack=None)
        elif operation in {"ready", "not-ready"}:
            state["ready"] = operation == "ready"
        elif operation in {"succeeded", "failed", "unavailable"}:
            state["finish"] = operation
        elif operation in {"pause-completion", "resume-completion"}:
            state["completion"] = operation == "resume-completion"
        elif operation in {"truncate", "hold"}:
            if state["held"] or state["ack"]:
                raise HTTPException(409, "Finish the previous controlled ACK fault")
            released.clear()
            state["ack"] = operation
        elif operation == "release":
            released.set()
        else:
            raise HTTPException(404)
        return {"operation": operation, "controlled_fixture": True, "ocr_executed": False}

    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", type=Path, required=True)
    parser.add_argument("--port", type=int, default=18182)
    parser.add_argument("--controlled-admission", action="store_true", required=True)
    args = parser.parse_args()
    if args.runtime.exists():
        raise FileExistsError("Use a fresh disposable runtime")
    if not 1024 <= args.port <= 65535:
        raise ValueError("Use a nonprivileged test port")
    uvicorn.run(
        reprocess_app(args.runtime, controlled_admission=args.controlled_admission),
        host="127.0.0.1",
        port=args.port,
        access_log=False,
    )


if __name__ == "__main__":
    main()
