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
