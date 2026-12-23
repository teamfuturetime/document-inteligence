"""Verify complete cross-report OCR evidence from a local review packet."""

import argparse
import json
from pathlib import Path
from tempfile import TemporaryDirectory

from docintel.config import ROOT
from docintel.evaluation import ocr_acceptance as audit
from docintel.evaluation import paddle_review_packet as packet
from verify_field_comparison import verify as verify_fields
from verify_region_comparison import verify as verify_regions


def verify(path, legacy=False):
    receipts = packet.unpack_verified(path)
    decision, digest = packet.reproduce_packet(
        receipts, ROOT / "scripts/verify_paddle_decision.py"
    )
    audit.check_resource_rounds(
        json.loads(receipts["performance"])["rows"], decision["performance"]
    )
    root = ROOT / "data/gemini-invoices"
    with TemporaryDirectory(prefix="ocr-acceptance-") as directory:
        paths = {
            role: Path(directory) / filename
            for role, filename in packet.role_filenames().items()
        }
        for role, content in receipts.items():
            paths[role].write_bytes(content)
        fields = verify_fields(
            root, paths["paddle"], paths["tesseract"], paths["comparison"]
        )
        regions = verify_regions(
            root, paths["paddle"], paths["tesseract"], paths["regions"], legacy
        )
    return {
        **audit.verify_acceptance(decision, fields, regions),
        "decision_sha256": digest,
        "receipt_sha256": decision["receipt_sha256"],
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--packet", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--legacy", action="store_true")
    parser.add_argument("--require-complete", action="store_true")
    args = parser.parse_args()
    report = verify(args.packet, args.legacy)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8", newline="\n") as stream:
        json.dump(report, stream, indent=2, allow_nan=False)
        stream.write("\n")
    print(
        json.dumps(
            {
                "evidence_verified": report["evidence_verified"],
                "acceptance_complete": report["acceptance_complete"],
                "gates": report["gates"],
            }
        )
    )
    return audit.acceptance_exit_code(report, args.require_complete)


if __name__ == "__main__":
    raise SystemExit(main())
