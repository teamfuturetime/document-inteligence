"""Read-only integrity check for Issue122 packet; does not attest native correctness."""

import argparse
import hashlib
import json
import re
from collections import Counter
from pathlib import Path

CASE_IDS = {
    f"{group}{number:02}"
    for group, count in {"A": 4, "B": 8, "C": 6, "D": 4, "E": 4, "F": 7, "G": 4}.items()
    for number in range(1, count + 1)
}
STATUSES = {"PASS", "FAIL", "PENDING", "NOT_RUN"}
ROLES = {
    "static",
    "system_ui",
    "controlled_provider",
    "controlled_callback",
    "native_backend",
    "jvm",
    "cleanup",
    "inventory",
}


def validate(packet: dict, directory: Path) -> dict:
    """Verify declared source shape, full membership and artifact bytes, without executing tests."""
    for name in ("frozen_main", "execution_commit", "production_tree"):
        if not isinstance(packet.get(name), str) or not re.fullmatch(
            r"[0-9a-f]{40}", packet[name]
        ):
            raise ValueError(f"Invalid {name}")
    cases = packet.get("cases")
    if not isinstance(cases, list) or any(not isinstance(c, dict) for c in cases):
        raise ValueError("Cases must be records")
    ids = [c.get("id") for c in cases]
    if (
        len(ids) != len(CASE_IDS)
        or any(not isinstance(i, str) for i in ids)
        or set(ids) != CASE_IDS
    ):
        raise ValueError("Require all original37 unique case IDs exactly once")
    root = directory.resolve(strict=True)
    verified = {}
    for case in cases:
        if case.get("status") not in STATUSES:
            raise ValueError("Invalid case status")
        evidence = case.get("evidence", [])
        if not isinstance(evidence, list) or (
            case["status"] == "PASS" and not evidence
        ):
            raise ValueError("PASS requires nonempty evidence references")
        for item in evidence:
            if not isinstance(item, dict) or item.get("role") not in ROLES:
                raise ValueError(
                    "Evidence role must distinguish actual and controlled paths"
                )
            name = item.get("path")
            digest = item.get("sha256")
            if not isinstance(name, str) or not name or Path(name).is_absolute():
                raise ValueError("Artifact must be a relative path")
            path = root / name
            if (
                not path.resolve(strict=True).is_relative_to(root)
                or not path.is_file()
                or path.is_symlink()
            ):
                raise ValueError("Artifact escapes packet or is not a regular file")
            if not isinstance(digest, str) or not re.fullmatch(r"[0-9a-f]{64}", digest):
                raise ValueError("Invalid SHA256")
            actual = hashlib.sha256(path.read_bytes()).hexdigest()
            if actual != digest:
                raise ValueError("Artifact digest mismatch")
            if name in verified and verified[name] != digest:
                raise ValueError("Conflicting artifact reference")
            verified[name] = digest
    counts = dict(Counter(c["status"] for c in cases))
    result = (
        "FAIL"
        if counts.get("FAIL")
        else "INCOMPLETE"
        if counts.get("PENDING", 0) + counts.get("NOT_RUN", 0)
        else "COMPLETE_REFERENCES"
    )
    return {
        "result": result,
        "counts": counts,
        "verified_files": len(verified),
        "native_correctness_attested": False,
        "reviewer_approval_attested": False,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("packet", type=Path)
    args = parser.parse_args()
    try:
        result = validate(
            json.loads(args.packet.read_text(encoding="utf-8")), args.packet.parent
        )
    except (OSError, ValueError, TypeError) as error:
        parser.exit(2, f"Packet invalid: {error}\n")
    print(json.dumps(result, indent=2))
    return 0 if result["result"] == "COMPLETE_REFERENCES" else 1


if __name__ == "__main__":
    raise SystemExit(main())
