"""Loopback-only #225 fixture: real auth/SQLite, seeded synthetic invoices, no OCR/provider."""

import argparse
import hashlib
import json
from contextlib import asynccontextmanager
from dataclasses import dataclass, field
from io import BytesIO
from pathlib import Path
from threading import Event

import uvicorn
from android_invoice_server import INVOICE_ID, INVOICE_RUN, invoice_app
from fastapi import Request
from fastapi.responses import Response
from PIL import Image
from starlette.concurrency import run_in_threadpool

from docintel.api.identity import require_identity
from docintel.domain.documents import DEFINITIONS, ProductPrediction, ProductRun
from docintel.domain.invoice import (
    COLUMNS,
    HEAD,
    Edit,
    EditedRow,
    InvoiceEdits,
    InvoiceMachine,
    MachineRow,
    cell,
)
from docintel.domain.models import Confidence
from docintel.services.documents import ProductError

APPLICATION_ID = "7" * 32
APPLICATION_RUN = "6" * 32
APPLICATION_VALUES = {
    "full_name": "Nguyễn Thử Nghiệm",
    "student_id": "001225",
    "date_of_birth": "2001-01-02",
    "class_name": "TH-01",
    "faculty": "Công nghệ thông tin",
    "request_content": "Đề nghị tổng hợp phục vụ kiểm thử",
    "request_date": "2026-12-21",
}


@dataclass
class HeldExport:
    release: Event = field(default_factory=Event)
    claimed: bool = False
    waiting: bool = False


def export_app(runtime: Path):
    app = invoice_app(runtime)
    original = app.router.lifespan_context
    # Test-only readback records remain in memory and are scoped to the actual session owner.
    responses: dict[tuple[str, str], bytes] = {}
    holds: dict[str, HeldExport] = {}

    @asynccontextmanager
    async def lifespan(application):
        async with original(application):
            header = {key: cell(key, None) for key in HEAD}
            header.update(
                buyer_name=cell("buyer_name", "Máy dự đoán ban đầu"),
                seller_tax_id=cell("seller_tax_id", "001000"),
                seller_phone=cell("seller_phone", "0900000001"),
                subtotal=cell("subtotal", "0"),
                discount_amount=cell("discount_amount", "0"),
                tax_rate=cell("tax_rate", "10.00"),
                tax_amount=cell("tax_amount", "0"),
                tax_included=cell("tax_included", "no"),
                invoice_time=cell("invoice_time", "09:30"),
            )
            rows = []
            for index, quantity in enumerate(("1.5", "2.00"), 1):
                cells = {key: cell(key, None) for key in COLUMNS}
                cells.update(
                    product_code=cell("product_code", "001"),
                    product_name=cell("product_name", f"Hàng tổng hợp số {index} 🛒"),
                    quantity=cell("quantity", quantity),
                    unit_price=cell("unit_price", "0"),
                    discount_amount=cell("discount_amount", "0"),
                    line_amount=cell("line_amount", "0"),
                )
                rows.append(MachineRow(row_id=str(index) * 32, cells=cells))
            machine = InvoiceMachine(header=header, rows=rows)
            edits = InvoiceEdits(
                header={"buyer_name": Edit(is_reviewed=True, reviewed_value="Bên mua đã lưu 🛒")},
                rows=[EditedRow(row_id=row.row_id, cells={}) for row in reversed(rows)],
            )
            image = BytesIO()
            Image.new("RGB", (120, 80), "white").save(image, format="PNG")
            data = image.getvalue()
            service = application.state.documents
            with service.repository.transaction(write=True) as connection:
                row = connection.execute(
                    "SELECT result_json FROM runs WHERE run_id=?", (INVOICE_RUN,)
                ).fetchone()
                run = ProductRun.model_validate_json(row[0]).model_copy(update={"invoice": machine})
                connection.execute(
                    "UPDATE runs SET result_json=? WHERE run_id=?",
                    (run.model_dump_json(), INVOICE_RUN),
                )
                saved = connection.execute(
                    "SELECT fields_json FROM revisions WHERE run_id=?", (INVOICE_RUN,)
                ).fetchone()
                fields = json.loads(saved[0])
                fields["_invoice"] = edits.model_dump()
                connection.execute(
                    "UPDATE revisions SET fields_json=? WHERE run_id=?",
                    (json.dumps(fields), INVOICE_RUN),
                )
                connection.execute(
                    "UPDATE documents SET input_sha256=? WHERE document_id=?",
                    (hashlib.sha256(data).hexdigest(), INVOICE_ID),
                )
                application_run = ProductRun(
                    run_id=APPLICATION_RUN,
                    status="succeeded",
                    created_at=run.created_at,
                    fields=[
                        ProductPrediction(
                            field_id=item.field_id,
                            raw_value=APPLICATION_VALUES[item.field_id],
                            normalized_value=APPLICATION_VALUES[item.field_id],
                            observation="found",
                            evidence_span_ids=[],
                            confidence=Confidence(),
                        )
                        for item in DEFINITIONS["don_de_nghi"]
                    ],
                    metadata={"controlled_fixture": True, "ocr_executed": False},
                )
                connection.execute(
                    "INSERT INTO documents(document_id,document_type,filename,data_origin,"
                    "input_sha256,image_width,image_height,created_at,latest_run_id,owner_id) "
                    "VALUES(?,?,?,?,?,?,?,?,?,?)",
                    (
                        APPLICATION_ID,
                        "don_de_nghi",
                        "synthetic-application.png",
                        "synthetic",
                        hashlib.sha256(data).hexdigest(),
                        120,
                        80,
                        run.created_at.isoformat(),
                        APPLICATION_RUN,
                        application.state.auth.identities.user("alpha")["user_id"],
                    ),
                )
                connection.execute(
                    "INSERT INTO runs(run_id,document_id,status,created_at,result_json) "
                    "VALUES(?,?,?,?,?)",
                    (
                        APPLICATION_RUN,
                        APPLICATION_ID,
                        "succeeded",
                        run.created_at.isoformat(),
                        application_run.model_dump_json(),
                    ),
                )
                connection.execute(
                    "INSERT INTO revisions VALUES(?,1,'confirmed',?,?)",
                    (
                        APPLICATION_RUN,
                        json.dumps(
                            {
                                key: {"is_reviewed": True, "reviewed_value": value}
                                for key, value in APPLICATION_VALUES.items()
                            }
                        ),
                        run.created_at.isoformat(),
                    ),
                )
            service.storage.write(INVOICE_ID, "source", data)
            service.storage.write(INVOICE_ID, "preview", data)
            service.storage.write(APPLICATION_ID, "source", data)
            service.storage.write(APPLICATION_ID, "preview", data)
            yield
            for held in holds.values():
                held.release.set()
            responses.clear()

    app.router.lifespan_context = lifespan

    @app.middleware("http")
    async def capture_export(request: Request, call_next):
        response = await call_next(request)
        parts = request.url.path.split("/")
        if (
            request.method == "GET"
            and len(parts) == 6
            and parts[:4] == ["", "api", "v1", "documents"]
            and parts[5] == "export"
            and response.status_code == 200
        ):
            chunks = bytearray()
            async for chunk in response.body_iterator:
                chunks.extend(chunk)
                if len(chunks) > 2_097_152:
                    raise RuntimeError("Synthetic export capture exceeded Android response budget")
            body = bytes(chunks)
            responses[(request.state.owner_id, parts[4])] = body
            held = holds.get(request.state.owner_id)
            if held is not None and not held.claimed:
                held.claimed = held.waiting = True
                try:
                    if not await run_in_threadpool(held.release.wait, 10):
                        return Response(status_code=504)
                finally:
                    held.waiting = False
            return Response(body, status_code=response.status_code, headers=dict(response.headers))
        return response

    @app.get("/api/v1/__export225/last/{document_id}", include_in_schema=False)
    def last_export(request: Request, document_id: str):
        owner = require_identity(request)
        body = responses.get((owner, document_id))
        if body is None:
            raise ProductError(404, "NOT_FOUND", "No export for this synthetic owner")
        return Response(body, media_type="application/json", headers={"Cache-Control": "no-store"})

    @app.post("/api/v1/__export225/hold/{action}", include_in_schema=False)
    def control(request: Request, action: str):
        owner = require_identity(request)  # Real session, Origin and CSRF checks remain active.
        if action == "arm":
            if owner in holds and holds[owner].waiting:
                raise ProductError(409, "ALREADY_HELD", "A synthetic export is already held")
            holds[owner] = HeldExport()
        elif action == "release":
            if owner in holds:
                holds[owner].release.set()
        else:
            raise ProductError(404, "NOT_FOUND", "Unknown synthetic export control")
        return {"done": True}

    @app.get("/api/v1/__export225/hold", include_in_schema=False)
    def held_status(request: Request):
        held = holds.get(require_identity(request))
        return {"claimed": bool(held and held.claimed), "waiting": bool(held and held.waiting)}

    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", type=Path, required=True)
    parser.add_argument("--port", type=int, required=True)
    args = parser.parse_args()
    if args.runtime.exists():
        raise FileExistsError("Use a fresh disposable runtime")
    if not 1024 <= args.port <= 65535:
        raise ValueError("Use a nonprivileged loopback port")
    uvicorn.run(export_app(args.runtime), host="127.0.0.1", port=args.port, access_log=False)


if __name__ == "__main__":
    main()
