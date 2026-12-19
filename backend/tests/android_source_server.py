"""Loopback synthetic source-image fixture: real auth/SQLite/GET, no OCR execution."""

import argparse
import hashlib
from contextlib import asynccontextmanager
from io import BytesIO
from pathlib import Path

import uvicorn
from android_session_server import DOCUMENTS, proof_app
from PIL import Image


def source_app(runtime: Path):
    app = proof_app(runtime)
    original = app.router.lifespan_context

    @asynccontextmanager
    async def lifespan(application):
        async with original(application):
            documents = application.state.documents
            for name, document_id in DOCUMENTS.items():
                image = Image.new("RGB", (120, 80), "red" if name == "alpha" else "blue")
                output = BytesIO()
                image.save(output, format="PNG")
                data = output.getvalue()
                documents.storage.write(document_id, "source", data)
                documents.storage.write(document_id, "preview", data)
                with documents.repository.transaction(write=True) as connection:
                    connection.execute(
                        "UPDATE documents SET image_width=120,image_height=80,"
                        "input_sha256=? WHERE document_id=?",
                        (hashlib.sha256(data).hexdigest(), document_id),
                    )
            yield

    app.router.lifespan_context = lifespan
    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", type=Path, required=True)
    parser.add_argument("--port", type=int, default=18185)
    args = parser.parse_args()
    if args.runtime.exists():
        raise FileExistsError("Use a new disposable runtime")
    if not 1024 <= args.port <= 65535:
        raise ValueError("Use a nonprivileged test port")
    uvicorn.run(source_app(args.runtime), host="127.0.0.1", port=args.port, access_log=False)


if __name__ == "__main__":
    main()
