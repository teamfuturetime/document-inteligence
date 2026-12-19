"""Loopback library fixture: real auth/SQLite API, explicitly seeded documents/review, no OCR."""

import argparse
import hashlib
import json
from contextlib import asynccontextmanager
from datetime import datetime
from io import BytesIO
from pathlib import Path

import uvicorn
from android_session_server import DOCUMENTS, proof_app
from fastapi import Request
from PIL import Image

from docintel.domain.documents import DEFINITIONS, ProductPrediction, ProductRun
from docintel.domain.models import Confidence

CONFIRMED_ID = DOCUMENTS["alpha"]
CONFIRMED_RUN = "1" * 32
VALUES = {
    "invoice_number": "000182",
    "invoice_date": "2026-12-18",
    "seller_name": "Synthetic Library",
    "total_amount": 0,
    "currency": "VND",
}


def library_app(runtime: Path):
    app = proof_app(runtime)
    original = app.router.lifespan_context
    app.state.library_writes = 0

    @app.middleware("http")
    async def count_document_writes(request: Request, call_next):
        if request.url.path.startswith("/api/v1/documents") and request.method != "GET":
            app.state.library_writes += 1
        return await call_next(request)

    @asynccontextmanager
    async def lifespan(application):
        async with original(application):
            documents = application.state.documents
            owner = application.state.auth.identities.user("alpha")["user_id"]
            image = Image.new("RGB", (120, 80), "white")
            output = BytesIO()
            image.save(output, format="PNG")
            data = output.getvalue()
            digest = hashlib.sha256(data).hexdigest()
            with documents.repository.transaction(write=True) as connection:
                for index in range(1, 11):
                    document_id, run_id = f"{index:032x}", f"{index + 1000:032x}"
                    created = f"2026-12-18T00:00:{index:02d}+00:00"
                    kind = "hoa_don" if index % 2 else "don_de_nghi"
                    status = ("queued", "running", "failed", "unavailable")[(index - 1) % 4]
                    connection.execute(
                        "INSERT INTO documents(document_id,document_type,filename,data_origin,"
                        "input_sha256,image_width,image_height,created_at,latest_run_id,owner_id) "
                        "VALUES(?,?,?,?,?,?,?,?,?,?)",
                        (
                            document_id,
                            kind,
                            f"library-{index:02d}.png",
                            "synthetic",
                            digest,
                            120,
                            80,
                            created,
                            run_id,
                            owner,
                        ),
                    )
                    connection.execute(
                        "INSERT INTO runs(run_id,document_id,status,created_at) VALUES(?,?,?,?)",
                        (run_id, document_id, status, created),
                    )
                for document_id in DOCUMENTS.values():
                    connection.execute(
                        "UPDATE documents SET input_sha256=?,image_width=120,image_height=80 "
                        "WHERE document_id=?",
                        (digest, document_id),
                    )
                connection.execute(
                    "UPDATE documents SET filename='confirmed-library.png' WHERE document_id=?",
                    (CONFIRMED_ID,),
                )
                controlled = ProductRun(
                    run_id=CONFIRMED_RUN,
                    status="succeeded",
                    created_at=datetime.fromisoformat("2026-12-05T00:00:00+00:00"),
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
                connection.execute(
                    "UPDATE runs SET status='succeeded',result_json=? WHERE run_id=?",
                    (controlled.model_dump_json(), CONFIRMED_RUN),
                )
                fields = {
                    key: {"is_reviewed": True, "reviewed_value": value}
                    for key, value in VALUES.items()
                }
                connection.execute(
                    "INSERT INTO revisions VALUES(?,3,'confirmed',?,?)",
                    (CONFIRMED_RUN, json.dumps(fields), "2026-12-18T00:00:00+00:00"),
                )
            for document_id in [*DOCUMENTS.values(), *(f"{index:032x}" for index in range(1, 11))]:
                documents.storage.write(document_id, "source", data)
                documents.storage.write(document_id, "preview", data)
            yield

    app.router.lifespan_context = lifespan

    @app.get("/__library/stats", include_in_schema=False)
    def statistics():
        with app.state.documents.repository.transaction() as connection:
            counts = {
                name: connection.execute(f"SELECT count(*) FROM {name}").fetchone()[0]
                for name in ("documents", "runs", "revisions", "events")
            }
        return {**counts, "document_writes": app.state.library_writes, "ocr_executed": False}

    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", type=Path, required=True)
    parser.add_argument("--port", type=int, default=18182)
    args = parser.parse_args()
    if args.runtime.exists():
        raise FileExistsError("Use a fresh disposable runtime")
    if not 1024 <= args.port <= 65535:
        raise ValueError("Use a nonprivileged test port")
    uvicorn.run(library_app(args.runtime), host="127.0.0.1", port=args.port, access_log=False)


if __name__ == "__main__":
    main()
