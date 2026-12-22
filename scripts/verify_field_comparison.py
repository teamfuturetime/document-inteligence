"""Verify comparison claims using frozen native predictions and authorized labels."""

import argparse
import json
from pathlib import Path

from compare_paddle_samples import (
    compare,
    field_disagreements,
    paired_coverage,
    summarize,
)
from docintel.config import ROOT
from docintel.evaluation import field_audit as audit
from docintel.evaluation.paddle_decision import read_receipt
from document_pipeline.paddle_sample_inventory import inventory, read_manifest


def verify(root, paddle_path, tesseract_path, comparison_path):
    paddle, paddle_hash = read_receipt(paddle_path)
    tesseract, tesseract_hash = read_receipt(tesseract_path)
    report, report_hash = read_receipt(comparison_path)
    audit.verify_receipt_binding(report, paddle_hash, tesseract_hash)
    manifest = read_manifest(root)
    _, source_hash = read_receipt(root / "manifest.json")
    statuses = {sample: status for sample, status, _ in inventory(root)}
    for engine, receipt in (("paddleocr", paddle), ("tesseract", tesseract)):
        audit.verify_native_header(receipt, engine, manifest["version"], source_hash)
        audit.verify_inventory(receipt, statuses)
        audit.verify_native_coverage(receipt)
    rows = compare(paddle, tesseract, root)
    coverage = paired_coverage(rows)
    metrics = summarize(rows)
    disagreements = field_disagreements(rows)
    audit.verify_field_rows(report, rows)
    audit.verify_comparison_coverage(report, coverage)
    audit.verify_comparison_summary(report, metrics, disagreements)
    return {
        "report_type": "verified_native_field_comparison",
        "source_manifest_sha256": source_hash,
        "comparison_sha256": report_hash,
        "receipt_sha256": report["receipt_sha256"],
        "coverage": coverage,
        "metrics": metrics,
        "disagreement_count": len(disagreements),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for option in ("paddle", "tesseract", "comparison", "output"):
        parser.add_argument(f"--{option}", type=Path, required=True)
    args = parser.parse_args()
    report = verify(
        ROOT / "data/gemini-invoices", args.paddle, args.tesseract, args.comparison
    )
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8", newline="\n") as stream:
        json.dump(report, stream, ensure_ascii=False, indent=2, allow_nan=False)
        stream.write("\n")
    print(json.dumps(report["coverage"]))


if __name__ == "__main__":
    main()
