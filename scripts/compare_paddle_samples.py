"""Compare finalized native predictions against the five shared field labels."""

import argparse
import hashlib
import json
import re
from collections import Counter
from pathlib import Path

from docintel.config import ROOT
from document_pipeline.paddle_sample_inventory import SAMPLE_IDS, read_manifest

FIELDS = ("invoice_number", "invoice_date", "seller_name", "total_amount", "currency")


def index_receipt(receipt: dict):
    rows = receipt["results"]
    indexed = {row["sample"]: row for row in rows}
    if len(rows) != len(indexed) or set(indexed) != set(SAMPLE_IDS):
        raise ValueError("Receipt must contain each HD01–HD10 exactly once")
    return indexed


def check_receipt_dataset(receipt, expected_engine, root, version):
    if receipt.get("dataset") != version:
        raise ValueError("Receipt dataset version mismatch")
    if receipt.get("engine", expected_engine) != expected_engine:
        raise ValueError("Receipt engine mismatch")
    manifest_hash = receipt.get("manifest_sha256")
    if (
        manifest_hash is not None
        and manifest_hash
        != hashlib.sha256((root / "manifest.json").read_bytes()).hexdigest()
    ):
        raise ValueError("Receipt manifest hash mismatch")


def check_native_prediction(row, sample, expected_engine, expected_hash):
    prediction = row["prediction"]
    metadata = prediction["metadata"]
    if (
        row.get("input_sha256") != expected_hash
        or metadata.get("input_sha256") != expected_hash
    ):
        raise ValueError(f"Input mismatch: {sample}")
    valid_engine = (
        metadata.get("engine") == "paddleocr"
        if expected_engine == "paddleocr"
        else (
            metadata.get("engine") in (None, "tesseract")
            and str(metadata.get("engine_version", "")).startswith("5.")
        )
    )
    if metadata.get("prediction_source") != "model" or not valid_engine:
        raise ValueError(f"Native engine provenance mismatch: {sample}")
    if prediction.get("document_type") != "hoa_don":
        raise ValueError(f"Unexpected document type: {sample}")
    return prediction


def field_values(prediction):
    fields = prediction["fields"]
    values = {field["field_id"]: field["normalized_value"] for field in fields}
    if len(fields) != len(values) or set(values) != set(FIELDS):
        raise ValueError("Prediction must contain exactly five unique fields")
    validate_field_types(values)
    return values


def validate_field_types(values):
    for field in FIELDS:
        value = values[field]
        required_type = int if field == "total_amount" else str
        if value is not None and type(value) is not required_type:
            raise ValueError(f"Invalid field value type: {field}")


def read_labels(root, sample, manifest):
    filename = f"expected/{sample}.json"
    data = (root / filename).read_bytes()
    if hashlib.sha256(data).hexdigest() != manifest["sha256"].get(filename):
        raise ValueError(f"Label hash mismatch: {sample}")
    label = json.loads(data)
    if label.get("sample_id") != sample or label.get("data_origin") != "synthetic":
        raise ValueError(f"Label identity mismatch: {sample}")
    values = {field: label["data"][field] for field in FIELDS}
    validate_field_types(values)
    return values


def check_pair_configuration(left, right, sample):
    for key in ("config_sha256", "rules_sha256"):
        first = left["metadata"].get(key)
        second = right["metadata"].get(key)
        if (
            not isinstance(first, str)
            or not re.fullmatch(r"[0-9a-f]{64}", first)
            or first != second
        ):
            raise ValueError(f"Configuration mismatch: {sample}/{key}")
    for key in ("config", "preprocessing"):
        if left["metadata"].get(key) != right["metadata"].get(key):
            raise ValueError(f"Configuration mismatch: {sample}/{key}")
    if any(left.get(key) != right.get(key) for key in ("image_width", "image_height")):
        raise ValueError(f"Source frame mismatch: {sample}")


def classify_field(value, expected):
    if expected is None:
        return "absent_agreement" if value is None else "false_positive"
    if value is None:
        return "missing"
    return "correct" if value == expected else "wrong"


def compare(paddle: dict, tesseract: dict, root: Path):
    manifest = read_manifest(root)
    check_receipt_dataset(paddle, "paddleocr", root, manifest["version"])
    check_receipt_dataset(tesseract, "tesseract", root, manifest["version"])
    first = index_receipt(paddle)
    other = index_receipt(tesseract)
    results = []
    for sample in SAMPLE_IDS:
        row, paired = first[sample], other[sample]
        if row["status"] != "inferred" or paired["status"] != "inferred":
            results.append(
                {
                    "sample": sample,
                    "paddle": row["status"],
                    "tesseract": paired["status"],
                }
            )
            continue
        expected_hash = manifest["sha256"].get(f"images/{sample}.png")
        if expected_hash is None:
            raise ValueError(f"Unregistered image: {sample}")
        left = check_native_prediction(row, sample, "paddleocr", expected_hash)
        right = check_native_prediction(paired, sample, "tesseract", expected_hash)
        check_pair_configuration(left, right, sample)
        label = read_labels(root, sample, manifest)
        left_values, right_values = field_values(left), field_values(right)
        fields = {}
        for name in FIELDS:
            values = (left_values[name], right_values[name])
            fields[name] = {
                engine: classify_field(value, label[name])
                for engine, value in zip(("paddle", "tesseract"), values, strict=True)
            }
        results.append(
            {
                "sample": sample,
                "fields": fields,
                "value_disagreements": [
                    name for name in FIELDS if left_values[name] != right_values[name]
                ],
            }
        )
    return results


def summarize(rows):
    paired = [row for row in rows if "fields" in row]
    return {
        engine: {
            "overall": dict(
                Counter(
                    row["fields"][field][engine] for row in paired for field in FIELDS
                )
            ),
            "by_field": {
                field: dict(Counter(row["fields"][field][engine] for row in paired))
                for field in FIELDS
            },
        }
        for engine in ("paddle", "tesseract")
    }


def field_disagreements(rows):
    disagreements = []
    for row in rows:
        for field, outcomes in row.get("fields", {}).items():
            if (
                field in row.get("value_disagreements", ())
                or outcomes["paddle"] != outcomes["tesseract"]
            ):
                disagreements.append(
                    {"sample": row["sample"], "field": field, **outcomes}
                )
    return disagreements


def paired_coverage(rows):
    unpaired = [row for row in rows if "fields" not in row]
    paired_count = len(rows) - len(unpaired)
    return {
        "requested_samples": len(SAMPLE_IDS),
        "paired_count": paired_count,
        "paired_field_count": paired_count * len(FIELDS),
        "unpaired": unpaired,
        "complete": paired_count == len(SAMPLE_IDS),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--paddle", type=Path, required=True)
    parser.add_argument("--tesseract", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if args.output.exists():
        parser.error("Output must be new")
    p, t = args.paddle.read_bytes(), args.tesseract.read_bytes()
    rows = compare(json.loads(p), json.loads(t), ROOT / "data/gemini-invoices")
    report = {
        "receipt_sha256": {
            "paddle": hashlib.sha256(p).hexdigest(),
            "tesseract": hashlib.sha256(t).hexdigest(),
        },
        "paired_count": sum("fields" in row for row in rows),
        "coverage": paired_coverage(rows),
        "results": rows,
        "metrics": summarize(rows),
        "disagreements": field_disagreements(rows),
    }
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report["metrics"]))


if __name__ == "__main__":
    main()
