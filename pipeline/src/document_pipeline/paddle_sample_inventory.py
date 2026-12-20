"""Inventory only the authorized synthetic HD01–HD10 image inputs."""

import hashlib
import json
from pathlib import Path

SAMPLE_IDS = tuple(f"HD{i:02d}" for i in range(1, 11))


def inventory(root: Path):
    manifest = json.loads((root / "manifest.json").read_bytes())
    entries = manifest["sha256"]
    seen = set()
    for sample in SAMPLE_IDS:
        relative = f"images/{sample}.png"
        image = root / relative
        expected = entries.get(relative)
        if expected is None or not image.is_file():
            yield sample, "missing", None
            continue
        data = image.read_bytes()
        digest = hashlib.sha256(data).hexdigest()
        if digest != expected:
            yield sample, "hash_mismatch", None
        elif digest in seen:
            yield sample, "duplicate_image", None
        else:
            seen.add(digest)
            yield sample, "verified", data
