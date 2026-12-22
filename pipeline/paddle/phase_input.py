"""Read only the explicitly prepared synthetic PNG inputs for the isolated profiler."""

import hashlib
import json
import re
from pathlib import Path

MAX_PREPARED_BYTES = 64 * 1024 * 1024
SAMPLE_IDS = tuple(f"HD{i:02d}" for i in range(1, 11))


def load_prepared(root: Path):
    manifest = json.loads((root / "manifest.json").read_bytes())
    if manifest.get("version") != "phase-inputs-v1":
        raise ValueError("Invalid prepared manifest version")
    records = manifest["records"]
    if [row["sample"] for row in records] != list(SAMPLE_IDS):
        raise ValueError("Prepared sample inventory must match HD01–HD10")
    inputs = []
    for row in records:
        if row["status"] != "prepared":
            continue
        filename = f"{row['sample']}.png"
        path = root / filename
        if (
            row["file"] != filename
            or path.is_symlink()
            or not path.resolve().is_relative_to(root.resolve())
        ):
            raise ValueError("Unsafe prepared input path")
        with path.open("rb") as stream:
            data = stream.read(MAX_PREPARED_BYTES + 1)
        if not data.startswith(b"\x89PNG\r\n\x1a\n") or len(data) > MAX_PREPARED_BYTES:
            raise ValueError("Invalid prepared PNG")
        if not re.fullmatch(r"[0-9a-f]{64}", row["input_sha256"]):
            raise ValueError("Invalid source input hash")
        if hashlib.sha256(data).hexdigest() != row["prepared_sha256"]:
            raise ValueError("Prepared input hash mismatch")
        inputs.append((row, data))
    if not inputs:
        raise ValueError("No verified prepared inputs")
    return inputs
