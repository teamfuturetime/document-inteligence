"""Validate selected source-region transcripts used only for post-inference evaluation."""

import hashlib
import io
import json
import re
import unicodedata
from pathlib import Path

from document_pipeline.paddle_sample_inventory import inventory, read_manifest, unique_entries
from PIL import Image, ImageOps

VERSION = "development-regions-v1"
MAX_SOURCE_PIXELS = 16_000_000
MAX_TRANSCRIPT_BYTES = 512 * 1024


def digest(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def load_region_transcripts(root: Path) -> list[dict]:
    source_manifest = read_manifest(root)
    transcript_root = root / "transcripts"
    manifest = json.loads(
        (transcript_root / "manifest.json").read_bytes(), object_pairs_hook=unique_entries
    )
    if manifest["version"] != VERSION:
        raise ValueError("Unsupported region transcript version")
    if manifest["source_manifest_sha256"] != digest(root / "manifest.json"):
        raise ValueError("Source manifest changed")
    entries = manifest["sha256"]
    if not isinstance(entries, dict) or any(
        not isinstance(value, str) or not re.fullmatch(r"[0-9a-f]{64}", value)
        for value in entries.values()
    ):
        raise ValueError("Invalid transcript manifest hashes")
    verified = {sample: data for sample, status, data in inventory(root) if status == "verified"}
    records = []
    for filename, expected in sorted(manifest["sha256"].items()):
        if not re.fullmatch(r"HD[0-9]{2}\.json", filename):
            raise ValueError("Invalid transcript path")
        path = transcript_root / filename
        if path.is_symlink() or not path.resolve().is_relative_to(transcript_root.resolve()):
            raise ValueError("Unsafe transcript path")
        if path.stat().st_size > MAX_TRANSCRIPT_BYTES:
            raise ValueError("Transcript exceeds byte budget")
        if digest(path) != expected:
            raise ValueError("Transcript hash mismatch")
        record = json.loads(path.read_bytes(), object_pairs_hook=unique_entries)
        sample = record["sample_id"]
        if filename != f"{sample}.json" or record["version"] != VERSION:
            raise ValueError("Transcript identity mismatch")
        image_digest = source_manifest["sha256"].get(f"images/{sample}.png")
        if (
            sample not in verified
            or image_digest != record["input_sha256"]
            or hashlib.sha256(verified[sample]).hexdigest() != image_digest
        ):
            raise ValueError("Transcript input hash mismatch")
        with Image.open(io.BytesIO(verified[sample])) as decoded:
            if decoded.format != "PNG" or decoded.width * decoded.height > MAX_SOURCE_PIXELS:
                raise ValueError("Unsupported transcript image format or dimensions")
            width, height = ImageOps.exif_transpose(decoded).size
        if record["source_size"] != [width, height]:
            raise ValueError("Transcript source frame mismatch")
        if (
            not isinstance(record.get("annotation_origin"), str)
            or not record["annotation_origin"].strip()
        ):
            raise ValueError("Missing annotation provenance")
        seen = set()
        for region in record["regions"]:
            region_id = region["region_id"]
            if (
                not isinstance(region_id, str)
                or not re.fullmatch(r"[a-z][a-z0-9_]*", region_id)
                or region_id in seen
            ):
                raise ValueError("Duplicate or empty region ID")
            seen.add(region_id)
            box = region["box"]
            if len(box) != 4 or any(type(coordinate) is not int for coordinate in box):
                raise ValueError("Invalid region coordinates")
            x0, y0, x1, y1 = box
            if not (0 <= x0 < x1 <= width and 0 <= y0 < y1 <= height):
                raise ValueError("Region outside source frame")
            value = region["text"]
            if (
                not isinstance(value, str)
                or not value.strip()
                or any(unicodedata.category(char).startswith("C") for char in value)
                or value != unicodedata.normalize("NFC", value)
            ):
                raise ValueError("Transcript text must be nonempty NFC")
        if not seen:
            raise ValueError("Empty transcript regions")
        records.append(record)
    return records
