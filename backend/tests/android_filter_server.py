"""Loopback-only filter acceptance: real library API plus explicit disposable fault controls."""

import argparse
import asyncio
from pathlib import Path

import uvicorn
from android_library_server import library_app
from fastapi import HTTPException, Request
from fastapi.responses import JSONResponse


def filter_app(runtime: Path):
    app = library_app(runtime)
    reads = []
    fault = {"next": None, "held": False}
    released = asyncio.Event()

    @app.middleware("http")
    async def controlled_list_read(request: Request, call_next):
        if request.method != "GET" or request.url.path != "/api/v1/documents":
            return await call_next(request)
        query = dict(request.query_params)
        entry = {"query": query, "result": "pending"}
        reads.append(entry)
        mode = fault["next"]
        fault["next"] = None
        if mode == "fail":
            entry["result"] = "controlled_503"
            return JSONResponse(
                {"detail": "Explicit synthetic transient read failure"}, status_code=503
            )
        response = await call_next(request)
        if mode == "hold":
            fault["held"] = True
            try:
                await asyncio.wait_for(released.wait(), timeout=10)
            except TimeoutError:
                entry["result"] = "controlled_hold_timeout"
                return JSONResponse({"detail": "Synthetic hold expired"}, status_code=503)
            finally:
                fault["held"] = False
        entry["result"] = response.status_code
        return response

    @app.get("/__filters/state", include_in_schema=False)
    async def state():
        return {"reads": reads, "held": fault["held"], "next": fault["next"], "ocr_executed": False}

    @app.post("/__filters/{operation}", include_in_schema=False)
    async def control(operation: str):
        if operation == "reset":
            fault["next"] = None
            released.set()
            reads.clear()
        elif operation in {"fail", "hold"}:
            if fault["held"] or fault["next"]:
                raise HTTPException(409, "Finish the current controlled fault first")
            if operation == "hold":
                released.clear()
            fault["next"] = operation
        elif operation == "release":
            released.set()
        elif operation in {"shrink", "restore"}:
            # Disposable fixture mutation: move the ten extras between two seeded owners.
            # Product endpoints and all document/run/review rows remain unchanged.
            name = "beta" if operation == "shrink" else "alpha"
            owner = app.state.auth.identities.user(name)["user_id"]
            with app.state.documents.repository.transaction(write=True) as connection:
                connection.executemany(
                    "UPDATE documents SET owner_id=? WHERE document_id=?",
                    [(owner, f"{index:032x}") for index in range(1, 11)],
                )
        else:
            raise HTTPException(404)
        return {"controlled_fixture": True, "operation": operation, "ocr_executed": False}

    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", required=True, type=Path)
    parser.add_argument("--port", type=int, default=18182)
    args = parser.parse_args()
    if args.runtime.exists():
        raise FileExistsError("Use a fresh disposable runtime")
    if not 1024 <= args.port <= 65535:
        raise ValueError("Use a nonprivileged test port")
    uvicorn.run(filter_app(args.runtime), host="127.0.0.1", port=args.port, access_log=False)


if __name__ == "__main__":
    main()
