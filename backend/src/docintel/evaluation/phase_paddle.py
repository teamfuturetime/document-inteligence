"""Launch the isolated optional Paddle profiler using verified model artifacts."""

import json
import os
import subprocess
from pathlib import Path

from docintel.services.local_ocr import verify_paddle_assets


def profile_paddle(runtime, prepared: Path, rounds: int, timeout_seconds: float = 600):
    if rounds < 3 or timeout_seconds <= 0:
        raise ValueError("Invalid profiler repetitions or deadline")
    models = verify_paddle_assets(runtime)
    command = [
        str(runtime.python.resolve()),
        str(runtime.worker.with_name("profile_phases.py").resolve()),
        "--prepared",
        str(prepared.resolve()),
        "--det",
        str(models["det"].resolve()),
        "--rec",
        str(models["rec"].resolve()),
        "--rounds",
        str(rounds),
    ]
    try:
        completed = subprocess.run(
            command,
            capture_output=True,
            timeout=timeout_seconds,
            check=False,
            env={
                key: value
                for key, value in os.environ.items()
                if not key.upper().startswith("DOCINTEL_")
            },
        )
    except (OSError, subprocess.TimeoutExpired) as error:
        raise RuntimeError("Paddle profiler unavailable or timed out") from error
    if completed.returncode or len(completed.stdout) > 1024 * 1024:
        raise RuntimeError("Paddle profiler failed")
    result = json.loads(completed.stdout)
    if result.get("engine") != "paddleocr" or result.get("threads") != 4:
        raise ValueError("Unexpected profiler engine or thread profile")
    return result
