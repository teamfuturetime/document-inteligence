"""Verify a frozen selected-region report using raw native tokens and transcripts."""

import argparse
import json
from pathlib import Path

from compare_paddle_samples import index_receipt
from docintel.config import ROOT
from docintel.evaluation import cer_audit as audit
from docintel.evaluation.paddle_decision import read_receipt
from docintel.evaluation.region_transcripts import load_region_transcripts
from evaluate_paddle_regions import evaluate


def verify(root, paddle_path, tesseract_path, region_path, legacy=False):
    paddle, paddle_hash = read_receipt(paddle_path)
    tesseract, tesseract_hash = read_receipt(tesseract_path)
    report, report_hash = read_receipt(region_path)
    manifest, source_hash = read_receipt(root / "manifest.json")
    _, transcript_hash = read_receipt(root / "transcripts/manifest.json")
    audit.verify_region_binding(report, paddle_hash, tesseract_hash, transcript_hash)
    for engine, receipt in (("paddleocr", paddle), ("tesseract", tesseract)):
        if (
            receipt.get("engine") != engine
            or receipt.get("dataset") != manifest["version"]
            or receipt.get("manifest_sha256") != source_hash
        ):
            raise ValueError("Native receipt provenance mismatch")
    records = load_region_transcripts(root)
    audit.preflight_region_budget(
        records, [index_receipt(paddle), index_receipt(tesseract)]
    )
    expected = evaluate(root, paddle, tesseract)
    audit.verify_region_coverage(report, expected)
    audit.verify_reconstructed_regions(report, expected)
    audit.verify_region_summaries(report, expected, legacy=legacy)
    audit.verify_region_outcomes(report, expected, legacy=legacy)
    return {
        "report_type": "verified_selected_region_comparison",
        "source_report_format": "legacy" if legacy else "expanded",
        "region_report_sha256": report_hash,
        "source_manifest_sha256": source_hash,
        "transcript_manifest_sha256": transcript_hash,
        "receipt_sha256": report["receipt_sha256"],
        "annotated_samples": expected["annotated_samples"],
        "requested_regions": expected["requested_regions"],
        "unavailable_samples": expected["unavailable_samples"],
        "summary": expected["summary"],
        "by_sample": expected["by_sample"],
        "outcome_counts": {
            key: len(rows) for key, rows in expected["paired_outcomes"].items()
        },
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for option in ("paddle", "tesseract", "regions", "output"):
        parser.add_argument(f"--{option}", type=Path, required=True)
    parser.add_argument(
        "--legacy",
        action="store_true",
        help="Require the original report layout without per-image/outcome fields",
    )
    args = parser.parse_args()
    report = verify(
        ROOT / "data/gemini-invoices",
        args.paddle,
        args.tesseract,
        args.regions,
        args.legacy,
    )
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8", newline="\n") as stream:
        json.dump(report, stream, ensure_ascii=False, indent=2, allow_nan=False)
        stream.write("\n")
    print(json.dumps(report["summary"]))


if __name__ == "__main__":
    main()
