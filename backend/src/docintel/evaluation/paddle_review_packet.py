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


def write_packet(output, receipts):
    import json
    from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

    manifest = packet_manifest(receipts)
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("xb") as stream, ZipFile(stream, mode="w") as archive:
        entries = {"manifest.json": json.dumps(manifest, indent=2).encode() + b"\n"}
        entries.update({f"{role}.json": receipts[role] for role in ROLES})
        for name, data in entries.items():
            info = ZipInfo(name)
            info.compress_type = ZIP_DEFLATED
            archive.writestr(info, data)
