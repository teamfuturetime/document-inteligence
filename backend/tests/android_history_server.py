"""Loopback-only history fixture: seeded multi-run/review events, real auth/SQLite, no OCR."""

import argparse
import json
from contextlib import asynccontextmanager
from pathlib import Path

import uvicorn
from android_library_server import CONFIRMED_ID, CONFIRMED_RUN, VALUES, library_app

OLD_RUN = "e" * 32
PRIVATE_CHANGE = "DO_NOT_RENDER_HISTORY_CHANGE"


def history_app(runtime: Path):
    app = library_app(runtime)
    original = app.router.lifespan_context

    @asynccontextmanager
    async def lifespan(application):
        async with original(application):
            with application.state.documents.repository.transaction(write=True) as connection:
                # Intentionally first in server ordering, but not documents.latest_run_id.
                connection.execute(
                    "INSERT INTO runs(run_id,document_id,status,created_at,finished_at,error_code) "
                    "VALUES(?,?,'failed',?,?,'CONTROLLED_HISTORY_FIXTURE')",
                    (
                        OLD_RUN,
                        CONFIRMED_ID,
                        "2026-12-17T00:00:00+07:00",
                        "2026-12-17T00:00:01+07:00",
                    ),
                )
                fields = {
                    key: {"is_reviewed": True, "reviewed_value": value}
                    for key, value in VALUES.items()
                }
                connection.execute(
                    "INSERT INTO revisions VALUES(?,2,'draft',?,?)",
                    (CONFIRMED_RUN, json.dumps(fields), "2026-12-18T00:00:00+00:00"),
                )
                for index, (run, revision, action) in enumerate(
                    [
                        (CONFIRMED_RUN, 2, "review_saved"),
                        (CONFIRMED_RUN, 3, "confirmed"),
                        (CONFIRMED_RUN, 3, "exported"),
                        (OLD_RUN, None, "future_private_action"),
                    ]
                ):
                    connection.execute(
                        "INSERT INTO events(document_id,run_id,revision,action,"
                        "occurred_at,changes_json) "
                        "VALUES(?,?,?,?,?,?)",
                        (
                            CONFIRMED_ID,
                            run,
                            revision,
                            action,
                            f"2026-12-18T00:00:0{index}+00:00",
                            json.dumps({"controlled_fixture": True, "private": PRIVATE_CHANGE}),
                        ),
                    )
            yield

    app.router.lifespan_context = lifespan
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
    uvicorn.run(history_app(args.runtime), host="127.0.0.1", port=args.port, access_log=False)


if __name__ == "__main__":
    main()
