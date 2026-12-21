"""Test-only historical engine metadata over real session/SQLite; no OCR/provider initialization."""

import argparse
import json
from contextlib import asynccontextmanager
from pathlib import Path

import uvicorn
from android_invoice_server import INVOICE_ID, INVOICE_RUN, invoice_app
from android_library_server import CONFIRMED_ID


def engine_history_app(runtime: Path):
    app = invoice_app(runtime)
    original = app.router.lifespan_context

    @asynccontextmanager
    async def lifespan(application):
        async with original(application):
            with application.state.documents.repository.transaction(write=True) as connection:
                for document_id, engine, version in (
                    (CONFIRMED_ID, "tesseract", "5.5.0"),
                    (INVOICE_ID, "paddleocr", "3.4.0"),
                ):
                    row = connection.execute(
                        "SELECT r.run_id,r.result_json FROM runs r JOIN documents d "
                        "ON r.run_id=d.latest_run_id WHERE d.document_id=?",
                        (document_id,),
                    ).fetchone()
                    value = json.loads(row["result_json"])
                    value.setdefault("metadata", {}).update(engine=engine, engine_version=version)
                    connection.execute(
                        "UPDATE runs SET result_json=? WHERE run_id=?",
                        (json.dumps(value), row["run_id"]),
                    )
                row = connection.execute(
                    "SELECT * FROM runs WHERE run_id=?", (INVOICE_RUN,)
                ).fetchone()
                for run_id, status, metadata in (
                    ("7" * 32, "succeeded", {"engine": "tesseract", "engine_version": "5.5.0"}),
                    ("6" * 32, "queued", {"local_engine": "paddleocr"}),
                    ("5" * 32, "failed", {"engine": "future-engine"}),
                ):
                    value = json.loads(row["result_json"])
                    metadata = {**metadata, "controlled_fixture": True, "ocr_executed": False}
                    value.update(run_id=run_id, status=status, metadata=metadata)
                    connection.execute(
                        "INSERT INTO runs(run_id,document_id,status,created_at,result_json) "
                        "VALUES(?,?,?,?,?)",
                        (run_id, INVOICE_ID, status, row["created_at"], json.dumps(value)),
                    )
            yield

    app.router.lifespan_context = lifespan
    return app


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", type=Path, required=True)
    parser.add_argument("--port", type=int, required=True)
    args = parser.parse_args()
    if args.runtime.exists() or not 1024 <= args.port <= 65535:
        raise ValueError("Use a fresh test runtime and nonprivileged loopback port")
    uvicorn.run(
        engine_history_app(args.runtime), host="127.0.0.1", port=args.port, access_log=False
    )
