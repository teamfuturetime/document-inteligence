"""Loopback-only synthetic Android session fixture; no OCR, real data or production entry point."""

import argparse
from contextlib import asynccontextmanager
from pathlib import Path

import uvicorn
from fastapi import HTTPException

from docintel.api.app import create_app
from docintel.config import Settings
from docintel.security import hash_password

SYNTHETIC_PASSWORD = "synthetic-passphrase-96"
DOCUMENTS = {"alpha": "a" * 32, "beta": "b" * 32}


def proof_app(runtime: Path, *, tesseract: Path | None = None, tessdata: Path | None = None):
    if (tesseract is None) != (tessdata is None):
        raise ValueError("Provide both the real Tesseract executable and verified tessdata")
    native = tesseract is not None
    tools = {"tesseract_executable": str(tesseract), "tessdata_dir": tessdata} if native else {}
    config = Settings(
        _env_file=None,
        runtime_dir=runtime,
        provider_mode="tesseract" if native else "unconfigured",
        auth_mode="session",
        session_cookie_secure=False,
        cors_origins=["http://localhost:5173"],
        max_login_attempts=100,
        **tools,
    )
    app = create_app(config, start_worker=native)
    original = app.router.lifespan_context
    users = {}

    @asynccontextmanager
    async def lifespan(application):
        async with original(application):
            identities = application.state.auth.identities
            encoded = hash_password(SYNTHETIC_PASSWORD)
            for index, (name, document_id) in enumerate(DOCUMENTS.items()):
                users[name] = identities.create_user(name, encoded)
                if native:
                    continue  # Native workflow starts empty; documents must come from real uploads.
                run_id = str(index + 1) * 32
                with identities.repository.transaction(write=True) as connection:
                    connection.execute(
                        "INSERT INTO documents(document_id,document_type,filename,data_origin,"
                        "input_sha256,image_width,image_height,created_at,latest_run_id,owner_id) "
                        "VALUES(?,?,?,?,?,?,?,?,?,?)",
                        (
                            document_id,
                            "hoa_don",
                            "synthetic.png",
                            "synthetic",
                            "0" * 64,
                            2,
                            2,
                            "2026-12-05T00:00:00+00:00",
                            run_id,
                            users[name],
                        ),
                    )
                    connection.execute(
                        "INSERT INTO runs(run_id,document_id,status,created_at) VALUES(?,?,?,?)",
                        (run_id, document_id, "queued", "2026-12-05T00:00:00+00:00"),
                    )
            yield

    app.router.lifespan_context = lifespan

    # Test fixture only. Never added by docintel.api.app.create_app or shipped in the APK.
    @app.post("/__proof/{operation}/{name}", include_in_schema=False)
    def invalidate(operation: str, name: str):
        if name not in users or operation not in {"expire", "revoke"}:
            raise HTTPException(404)
        with app.state.auth.identities.repository.transaction(write=True) as connection:
            if operation == "expire":
                connection.execute(
                    "UPDATE sessions SET expires_at=0 WHERE user_id=?", (users[name],)
                )
            else:
                connection.execute("DELETE FROM sessions WHERE user_id=?", (users[name],))
        return {"status": "done"}

    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", required=True, type=Path)
    parser.add_argument("--port", type=int, default=18096)
    parser.add_argument("--tesseract", type=Path)
    parser.add_argument("--tessdata", type=Path)
    args = parser.parse_args()
    if args.runtime.exists():
        raise FileExistsError("Use a new disposable runtime; never reuse user data")
    if not 1024 <= args.port <= 65535:
        raise ValueError("Use a nonprivileged test port")
    app = proof_app(args.runtime, tesseract=args.tesseract, tessdata=args.tessdata)
    uvicorn.run(app, host="127.0.0.1", port=args.port, access_log=False)


if __name__ == "__main__":
    main()
