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


def read_packet(path):
    import stat
    from zipfile import ZipFile

    from docintel.evaluation.paddle_decision import MAX_RECEIPT_BYTES

    expected = {"manifest.json", *role_filenames().values()}
    if path.stat().st_size > (len(expected) * MAX_RECEIPT_BYTES + 1_000_000):
        raise ValueError("Evidence archive exceeds byte budget")
    with ZipFile(path) as archive:
        entries = archive.infolist()
        names = [info.filename for info in entries]
        if len(names) != len(set(names)) or set(names) != expected:
            raise ValueError("Unexpected or duplicate evidence archive members")
        for info in entries:
            if (
                info.is_dir()
                or stat.S_ISLNK(info.external_attr >> 16)
                or info.flag_bits & 1
                or not 0 < info.file_size <= MAX_RECEIPT_BYTES
            ):
                raise ValueError("Unsafe or oversized evidence archive member")
        return {name: archive.read(name) for name in names}


def unpack_verified(path):
    import json

    from docintel.evaluation.paddle_decision import invalid_constant, unique_keys

    entries = read_packet(path)
    manifest = json.loads(
        entries["manifest.json"], object_pairs_hook=unique_keys, parse_constant=invalid_constant
    )
    receipts = {role: entries[name] for role, name in role_filenames().items()}
    if manifest != packet_manifest(receipts):
        raise ValueError("Evidence archive manifest mismatch")
    return receipts


def reproduce_packet(receipts, verifier, timeout_seconds=120):
    import subprocess
    import sys
    from pathlib import Path
    from tempfile import TemporaryDirectory

    from docintel.evaluation.paddle_decision import read_receipt

    check_roles(receipts)
    with TemporaryDirectory(prefix="paddle-review-") as directory:
        root = Path(directory)
        command = [sys.executable, str(verifier)]
        for role, filename in role_filenames().items():
            path = root / filename
            path.write_bytes(receipts[role])
            command.extend([f"--{role}", str(path)])
        output = root / "verified.json"
        command.extend(["--output", str(output)])
        subprocess.run(command, check=True, timeout=timeout_seconds, capture_output=True)
        report, digest = read_receipt(output)
        return report, digest


def create_verified_packet(paths, output, verifier):
    if output.exists():
        raise FileExistsError(output)
    receipts = snapshot_receipts(paths)
    report, digest = reproduce_packet(receipts, verifier)
    write_packet(output, receipts)
    return report, digest
