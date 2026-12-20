"""Loopback invoice219 fixture: real auth/SQLite/export counters, synthetic seed, no OCR."""

import argparse
import json
from contextlib import asynccontextmanager
from datetime import UTC, datetime
from pathlib import Path

import uvicorn
from android_library_server import VALUES, library_app
from fastapi import Request

from docintel.domain.documents import DEFINITIONS, ProductPrediction, ProductRun
from docintel.domain.invoice import COLUMNS, HEAD, InvoiceEdits, InvoiceMachine, MachineRow, cell
from docintel.domain.models import Confidence

INVOICE_ID = "8" * 32
INVOICE_RUN = "9" * 32


def invoice_app(runtime: Path):
    app = library_app(runtime)
    original = app.router.lifespan_context
    counts = {"detail_gets": 0, "export_gets": 0}

    @asynccontextmanager
    async def lifespan(application):
        async with original(application):
            service = application.state.documents
            owner = application.state.auth.identities.user("alpha")["user_id"]
            now = datetime.now(UTC)
            machine = InvoiceMachine(
                header={key: cell(key, None) for key in HEAD},
                rows=[MachineRow(cells={key: cell(key, None) for key in COLUMNS})],
            )
            run = ProductRun(
                run_id=INVOICE_RUN,
                status="succeeded",
                created_at=now,
                invoice=machine,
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
                ],
                metadata={"controlled_fixture": True, "ocr_executed": False},
            )
            fields = {
                key: {"is_reviewed": True, "reviewed_value": value} for key, value in VALUES.items()
            }
            fields["_invoice"] = InvoiceEdits.initial(machine).model_dump()
            with service.repository.transaction(write=True) as connection:
                connection.execute(
                    "INSERT INTO documents(document_id,document_type,filename,data_origin,"
                    "input_sha256,image_width,image_height,created_at,latest_run_id,owner_id) "
                    "VALUES(?,?,?,?,?,?,?,?,?,?)",
                    (
                        INVOICE_ID,
                        "hoa_don",
                        "synthetic-v2.png",
                        "synthetic",
                        "c" * 64,
                        120,
                        80,
                        now.isoformat(),
                        INVOICE_RUN,
                        owner,
                    ),
                )
                connection.execute(
                    "INSERT INTO runs(run_id,document_id,status,created_at,result_json) "
                    "VALUES(?,?,?,?,?)",
                    (INVOICE_RUN, INVOICE_ID, "succeeded", now.isoformat(), run.model_dump_json()),
                )
                connection.execute(
                    "INSERT INTO revisions VALUES(?,1,'confirmed',?,?)",
                    (INVOICE_RUN, json.dumps(fields), now.isoformat()),
                )
            yield

    app.router.lifespan_context = lifespan

    @app.middleware("http")
    async def count_requests(request: Request, call_next):
        parts = request.url.path.split("/")
        if request.method == "GET" and parts[:4] == ["", "api", "v1", "documents"]:
            if len(parts) == 5:
                counts["detail_gets"] += 1
            elif len(parts) == 6 and parts[5] == "export":
                counts["export_gets"] += 1
        return await call_next(request)

    @app.get("/__invoice219/stats", include_in_schema=False)
    def stats():
        with app.state.documents.repository.transaction() as connection:
            exports = connection.execute(
                "SELECT count(*) FROM events WHERE action='exported'"
            ).fetchone()[0]
        return {**counts, "export_events": exports, "ocr_executed": False}

    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", type=Path, required=True)
    parser.add_argument("--port", type=int, default=18189)
    args = parser.parse_args()
    if args.runtime.exists():
        raise FileExistsError("Use a fresh disposable runtime")
    if not 1024 <= args.port <= 65535:
        raise ValueError("Use a nonprivileged loopback test port")
    uvicorn.run(invoice_app(args.runtime), host="127.0.0.1", port=args.port, access_log=False)


if __name__ == "__main__":
    main()
