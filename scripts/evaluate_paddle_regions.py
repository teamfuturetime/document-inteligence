"""Evaluate selected source-region transcripts against locked paired native receipts."""

import argparse
import hashlib
import json
from pathlib import Path

from compare_paddle_samples import (
    check_native_prediction,
    check_pair_configuration,
    check_receipt_dataset,
    index_receipt,
)
from docintel.config import ROOT
from docintel.evaluation.region_metrics import (
    compare_region,
    load_native_receipt,
    paired_region_outcomes,
    summarize_regions,
    summarize_sample_regions,
    validate_source_tokens,
)
from docintel.evaluation.region_transcripts import load_region_transcripts
from document_pipeline.paddle_sample_inventory import read_manifest


def evaluate(root: Path, paddle: dict, tesseract: dict) -> dict:
    manifest = read_manifest(root)
    check_receipt_dataset(paddle, "paddleocr", root, manifest["version"])
    check_receipt_dataset(tesseract, "tesseract", root, manifest["version"])
    indexed = {
        "paddleocr": index_receipt(paddle),
        "tesseract": index_receipt(tesseract),
    }
    regions = []
    unavailable = []
    records = load_region_transcripts(root)
    for record in records:
        sample = record["sample_id"]
        rows = {engine: values[sample] for engine, values in indexed.items()}
        statuses = {engine: row["status"] for engine, row in rows.items()}
        if any(status != "inferred" for status in statuses.values()):
            unavailable.append(
                {
                    "sample": sample,
                    "statuses": statuses,
                    "region_count": len(record["regions"]),
                }
            )
            continue
        predictions = {
            engine: check_native_prediction(row, sample, engine, record["input_sha256"])
            for engine, row in rows.items()
        }
        check_pair_configuration(
            predictions["paddleocr"], predictions["tesseract"], sample
        )
        for prediction in predictions.values():
            if [prediction["image_width"], prediction["image_height"]] != record[
                "source_size"
            ]:
                raise ValueError(f"Transcript frame mismatch: {sample}")
            validate_source_tokens(prediction["tokens"], *record["source_size"])
        regions.extend(
            {"sample": sample, **compare_region(region, predictions)}
            for region in record["regions"]
        )
    return {
        "report_type": "selected_region_development_diagnostic",
        "unavailable_samples": unavailable,
        "annotated_samples": [record["sample_id"] for record in records],
        "requested_regions": sum(len(record["regions"]) for record in records),
        "summary": summarize_regions(regions),
        "by_sample": summarize_sample_regions(records, regions),
        "paired_outcomes": paired_region_outcomes(regions),
        "regions": regions,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--paddle", type=Path, required=True)
    parser.add_argument("--tesseract", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    paddle, paddle_receipt = load_native_receipt(args.paddle)
    tesseract, tesseract_receipt = load_native_receipt(args.tesseract)
    root = ROOT / "data/gemini-invoices"
    report = evaluate(root, paddle_receipt, tesseract_receipt)
    report["receipt_sha256"] = {
        "paddleocr": hashlib.sha256(paddle).hexdigest(),
        "tesseract": hashlib.sha256(tesseract).hexdigest(),
    }
    report["transcript_manifest_sha256"] = hashlib.sha256(
        (root / "transcripts/manifest.json").read_bytes()
    ).hexdigest()
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8", newline="\n") as stream:
        stream.write(json.dumps(report, ensure_ascii=False, indent=2) + "\n")
    print(json.dumps(report["summary"]))


if __name__ == "__main__":
    main()
