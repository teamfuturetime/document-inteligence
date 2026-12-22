"""Audit the paired Paddle experiment without running inference or changing defaults."""

import argparse
import json
from pathlib import Path

from compare_paddle_samples import check_pair_configuration, index_receipt
from docintel.config import ROOT
from docintel.evaluation import paddle_decision as audit
from docintel.evaluation.region_transcripts import load_region_transcripts
from document_pipeline.paddle_sample_inventory import read_manifest
from measure_paddle_performance import summarize_pairs


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    names = (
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
    for name in (*names, "output"):
        parser.add_argument(f"--{name}", type=Path, required=True)
    args = parser.parse_args()
    receipts = {}
    hashes = {}
    for name in names:
        receipts[name], hashes[name] = audit.read_receipt(
            getattr(args, name.replace("-", "_"))
        )

    manifest_path = ROOT / "data/gemini-invoices"
    manifest = read_manifest(manifest_path)
    native_hashes = {"paddleocr": hashes["paddle"], "tesseract": hashes["tesseract"]}
    left = audit.native_inputs(receipts["paddle"], "paddleocr", manifest)
    right = audit.native_inputs(receipts["tesseract"], "tesseract", manifest)
    if not left or left != right:
        raise ValueError("Native receipt cohorts must be identical and nonempty")

    paddle_rows = index_receipt(receipts["paddle"])
    tesseract_rows = index_receipt(receipts["tesseract"])
    for sample in left:
        check_pair_configuration(
            paddle_rows[sample]["prediction"],
            tesseract_rows[sample]["prediction"],
            sample,
        )

    _, source_hash = audit.read_receipt(manifest_path / "manifest.json")
    audit.audit_transcript_manifest(receipts["transcript-manifest"], source_hash, left)
    _, local_transcript_hash = audit.read_receipt(
        manifest_path / "transcripts/manifest.json"
    )
    if local_transcript_hash != hashes["transcript-manifest"]:
        raise ValueError("Local transcript manifest mismatch")
    annotations = load_region_transcripts(manifest_path)
    report = {
        "receipt_sha256": hashes,
        "comparison": audit.audit_comparison(
            receipts["comparison"], native_hashes, left
        ),
        "performance": audit.audit_resource(
            receipts["performance"], native_hashes, left, summarize_pairs
        ),
        "regions": audit.audit_regions(
            receipts["regions"],
            native_hashes,
            hashes["transcript-manifest"],
            left,
            annotations,
        ),
        "phases": audit.audit_phases(
            receipts["phases"],
            receipts["prepared-manifest"],
            hashes["prepared-manifest"],
            left,
        ),
        "native_workflow": audit.audit_native_workflow(receipts["native-workflow"]),
        "decision": audit.decision_status(left),
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8", newline="\n") as stream:
        json.dump(report, stream, ensure_ascii=False, indent=2, allow_nan=False)
        stream.write("\n")
    print(json.dumps(report["decision"], indent=2))


if __name__ == "__main__":
    main()
