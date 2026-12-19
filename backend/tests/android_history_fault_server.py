"""Explicit loopback faults for Android history isolation/retry proofs; never production routes."""

import argparse
import asyncio
from pathlib import Path

import uvicorn
from android_history_server import history_app
from fastapi import HTTPException, Request
from fastapi.responses import JSONResponse


def history_fault_app(runtime: Path):
    app = history_app(runtime)
    reads = []
    state = {"next": None, "held": False}
    released = asyncio.Event()

    @app.middleware("http")
    async def fault(request: Request, call_next):
        if not (
            request.method == "GET"
            and request.url.path.startswith("/api/v1/documents/")
            and request.url.path.endswith("/history")
        ):
            return await call_next(request)
        entry = {"document_id": request.url.path.split("/")[-2], "result": "pending"}
        reads.append(entry)
        mode = state["next"]
        state["next"] = None
        if mode == "fail":
            entry["result"] = "controlled_503"
            return JSONResponse({"detail": "Explicit history fault"}, status_code=503)
        if mode == "empty":
            entry["result"] = "controlled_empty"
            return JSONResponse({"runs": [], "events": []})
        response = await call_next(request)
        if mode == "hold":
            state["held"] = True
            try:
                await asyncio.wait_for(released.wait(), timeout=10)
            except TimeoutError:
                entry["result"] = "controlled_hold_timeout"
                return JSONResponse({"detail": "Synthetic hold expired"}, status_code=503)
            finally:
                state["held"] = False
        entry["result"] = response.status_code
        return response

    @app.get("/__history/state", include_in_schema=False)
    async def status():
        return {**state, "reads": reads, "ocr_executed": False}

    @app.post("/__history/{operation}", include_in_schema=False)
    async def control(operation: str):
        if operation == "reset":
            released.set()
            reads.clear()
            state["next"] = None
        elif operation in {"fail", "hold", "empty"}:
            if state["held"] or state["next"]:
                raise HTTPException(409, "Finish the current synthetic fault")
            if operation == "hold":
                released.clear()
            state["next"] = operation
        elif operation == "release":
            released.set()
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
    uvicorn.run(history_fault_app(args.runtime), host="127.0.0.1", port=args.port, access_log=False)


if __name__ == "__main__":
    main()
