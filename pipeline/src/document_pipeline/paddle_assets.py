"""Verify local Paddle model files without importing an OCR runtime or using a network."""

import hashlib
import json
from pathlib import Path


class PaddleAssetError(ValueError):
    """A model artifact is missing or does not match the pinned manifest."""


def read_model_manifest(path: Path) -> dict:
    return json.loads(path.read_bytes())


def file_sha256(path: Path) -> str:
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def verify_model_files(root: Path, manifest: dict) -> dict[str, Path]:
    directories = {}
    for role, model in manifest["models"].items():
        directory = root / model["id"]
        for filename, expected in model["files"].items():
            artifact = directory / filename
            if not artifact.is_file():
                raise PaddleAssetError(f"Missing Paddle artifact: {role}/{filename}")
            if file_sha256(artifact) != expected:
                raise PaddleAssetError(f"Paddle artifact SHA-256 mismatch: {role}/{filename}")
        directories[role] = directory
    return directories
