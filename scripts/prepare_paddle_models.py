"""Explicit setup or offline verification of the pinned Paddle CPU models."""

import argparse
import tempfile
from pathlib import Path
from urllib.request import urlopen

from docintel.config import ROOT
from document_pipeline.paddle_assets import (
    PaddleAssetError,
    file_sha256,
    read_model_manifest,
    verify_model_files,
)

MANIFEST = ROOT / "pipeline/paddle/models.json"


def prepare(root: Path, manifest: dict) -> None:
    for model in manifest["models"].values():
        directory = root / model["id"]
        directory.mkdir(parents=True, exist_ok=True)
        for filename, sha256 in model["files"].items():
            destination = directory / filename
            if destination.is_file():
                if file_sha256(destination) != sha256:
                    raise PaddleAssetError(
                        f"Existing artifact hash mismatch: {filename}"
                    )
                continue
            url = (
                f"https://huggingface.co/{manifest['publisher']}/{model['id']}"
                f"/resolve/{model['revision']}/{filename}"
            )
            with tempfile.NamedTemporaryFile(dir=directory, delete=False) as temporary:
                partial = Path(temporary.name)
            try:
                with urlopen(url, timeout=60) as response, partial.open("wb") as stream:
                    while chunk := response.read(1024 * 1024):
                        stream.write(chunk)
                if file_sha256(partial) != sha256:
                    raise PaddleAssetError(
                        f"Downloaded artifact hash mismatch: {filename}"
                    )
                partial.replace(destination)
            finally:
                partial.unlink(missing_ok=True)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=ROOT / "runtime/paddle-cpu/models")
    parser.add_argument(
        "--download", action="store_true", help="Explicitly fetch missing artifacts"
    )
    args = parser.parse_args()
    manifest = read_model_manifest(MANIFEST)
    try:
        if args.download:
            prepare(args.root, manifest)
        verify_model_files(args.root, manifest)
    except (OSError, PaddleAssetError) as error:
        parser.exit(1, f"Paddle asset check failed: {error}\n")
    print("Paddle model artifact SHA-256 CHECK PASS")


if __name__ == "__main__":
    main()
