"""Inventory only the authorized synthetic HD01–HD10 image inputs."""

import hashlib
import json
import re
from pathlib import Path

SAMPLE_IDS = tuple(f"HD{i:02d}" for i in range(1, 11))
MAX_IMAGE_BYTES = 5_242_880


def unique_entries(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Duplicate manifest key: {key}")
        result[key] = value
    return result


def read_manifest(root: Path) -> dict:
    manifest = json.loads((root / "manifest.json").read_bytes(), object_pairs_hook=unique_entries)
    if manifest.get("version") != "synthetic-v1":
        raise ValueError("Unsupported synthetic manifest version")
    entries = manifest.get("sha256")
    if not isinstance(entries, dict) or any(
        not isinstance(digest, str) or not re.fullmatch(r"[0-9a-f]{64}", digest)
        for digest in entries.values()
    ):
        raise ValueError("Invalid manifest SHA-256 entries")
    return manifest


def inventory(root: Path):
    entries = read_manifest(root)["sha256"]
    seen = set()
    for sample in SAMPLE_IDS:
        relative = f"images/{sample}.png"
        image = root / relative
        expected = entries.get(relative)
        if not image.is_file():
            yield sample, "missing", None
            continue
        if expected is None:
            yield sample, "unregistered_image", None
            continue
        if image.is_symlink() or not image.resolve().is_relative_to(root.resolve()):
            yield sample, "unsafe_path", None
            continue
        try:
            with image.open("rb") as stream:
                data = stream.read(MAX_IMAGE_BYTES + 1)
        except OSError:
            yield sample, "unreadable_image", None
            continue
        if len(data) > MAX_IMAGE_BYTES:
            yield sample, "image_too_large", None
            continue
        digest = hashlib.sha256(data).hexdigest()
        if digest != expected:
            yield sample, "hash_mismatch", None
        elif digest in seen:
            yield sample, "duplicate_image", None
        else:
            seen.add(digest)
            yield sample, "verified", data
