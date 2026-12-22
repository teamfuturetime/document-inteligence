"""Create or independently verify a local nine-receipt Paddle evidence packet."""

import argparse
import json
from pathlib import Path

from docintel.config import ROOT
from docintel.evaluation import paddle_review_packet as packet


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    subcommands = parser.add_subparsers(dest="action", required=True)
    create = subcommands.add_parser("create")
    for role in packet.ROLES:
        create.add_argument(f"--{role}", type=Path, required=True)
    create.add_argument("--output", type=Path, required=True)
    verify = subcommands.add_parser("verify")
    verify.add_argument("--packet", type=Path, required=True)
    args = parser.parse_args()
    verifier = ROOT / "scripts/verify_paddle_decision.py"
    if args.action == "create":
        paths = {role: getattr(args, role.replace("-", "_")) for role in packet.ROLES}
        report, digest = packet.create_verified_packet(paths, args.output, verifier)
    else:
        report, digest = packet.reproduce_packet(
            packet.unpack_verified(args.packet), verifier
        )
    print(
        json.dumps(
            {"decision": report["decision"], "verified_report_sha256": digest}, indent=2
        )
    )


if __name__ == "__main__":
    main()
