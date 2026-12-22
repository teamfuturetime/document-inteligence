"""Portable local evidence packets for the Paddle development experiment."""

ROLES = (
    "paddle",
    "tesseract",
    "comparison",
    "performance",
    "regions",
    "transcript-manifest",
    "phases",
    "prepared-manifest",
    "native-workflow",
)
VERSION = "paddle-review-packet-v1"


def role_filenames():
    return {role: f"{role}.json" for role in ROLES}


def check_roles(entries):
    if set(entries) != set(ROLES):
        raise ValueError("Evidence packet requires exactly nine receipt roles")


def snapshot_receipts(paths):
    from docintel.evaluation.paddle_decision import MAX_RECEIPT_BYTES

    check_roles(paths)
    result = {}
    for role, path in paths.items():
        if not path.is_file() or path.is_symlink():
            raise ValueError(f"Receipt must be a regular file: {role}")
        with path.open("rb") as stream:
            data = stream.read(MAX_RECEIPT_BYTES + 1)
        if not data or len(data) > MAX_RECEIPT_BYTES:
            raise ValueError(f"Receipt byte budget exceeded: {role}")
        result[role] = data
    return result


def packet_manifest(receipts):
    import hashlib

    check_roles(receipts)
    return {
        "version": VERSION,
        "receipts": {
            role: {
                "filename": f"{role}.json",
                "bytes": len(receipts[role]),
                "sha256": hashlib.sha256(receipts[role]).hexdigest(),
            }
            for role in ROLES
        },
    }
