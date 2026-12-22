"""Audit decision evidence from immutable post-inference receipts."""

import hashlib
import json
from pathlib import Path

MAX_RECEIPT_BYTES = 8 * 1024 * 1024


def unique_keys(pairs):
    value = {}
    for key, item in pairs:
        if key in value:
            raise ValueError(f"Duplicate receipt key: {key}")
        value[key] = item
    return value


def invalid_constant(value):
    raise ValueError(f"Non-finite receipt constant: {value}")


def read_receipt(path: Path):
    with path.open("rb") as stream:
        content = stream.read(MAX_RECEIPT_BYTES + 1)
    if len(content) > MAX_RECEIPT_BYTES:
        raise ValueError("Receipt exceeds byte budget")
    receipt = json.loads(content, object_pairs_hook=unique_keys, parse_constant=invalid_constant)
    if not isinstance(receipt, dict):
        raise ValueError("Receipt root must be an object")
    return receipt, hashlib.sha256(content).hexdigest()


def native_inputs(receipt, engine, manifest):
    from document_pipeline.paddle_sample_inventory import SAMPLE_IDS

    if receipt.get("dataset") != manifest["version"] or receipt.get("engine") != engine:
        raise ValueError("Native receipt identity mismatch")
    rows = receipt["results"]
    if sorted(row["sample"] for row in rows) != list(SAMPLE_IDS):
        raise ValueError("Native receipt sample coverage mismatch")
    inputs = {}
    for row in rows:
        if row["status"] != "inferred":
            continue
        sample = row["sample"]
        digest = row["input_sha256"]
        metadata = row["prediction"]["metadata"]
        if (
            digest != manifest["sha256"].get(f"images/{sample}.png")
            or metadata["input_sha256"] != digest
        ):
            raise ValueError("Native receipt input hash mismatch")
        if metadata.get("prediction_source") != "model":
            raise ValueError("Native prediction source mismatch")
        inputs[sample] = digest
    return inputs
