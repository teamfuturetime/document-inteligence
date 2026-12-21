"""Run paired-source development inventory using only manifest-verified image bytes."""

import argparse
import hashlib
import json
import os
from collections import Counter
from pathlib import Path

from docintel.config import ROOT, Settings
from document_pipeline.config import PipelineConfig
from document_pipeline.errors import PipelineError
from document_pipeline.paddle import PaddleRuntime
from document_pipeline.paddle_sample_inventory import (
    SAMPLE_IDS,
    inventory,
    read_manifest,
)
from document_pipeline.provenance import runtime_metadata
from document_pipeline.service import DocumentPipeline


def evidence_valid(result):
    expected_fields = {
        "invoice_number",
        "invoice_date",
        "seller_name",
        "total_amount",
        "currency",
    }
    if (
        len(result.fields) != len(expected_fields)
        or {field.field_id for field in result.fields} != expected_fields
    ):
        return False
    ids = {token.token_id for token in result.tokens}
    if len(ids) != len(result.tokens):
        return False
    for token in result.tokens:
        x0, y0, x1, y1 = token.box
        if not (
            0 <= x0 < x1 <= result.image_width and 0 <= y0 < y1 <= result.image_height
        ):
            return False
    return all(
        set(field.evidence_token_ids) <= ids
        and (field.normalized_value is None or bool(field.evidence_token_ids))
        for field in result.fields
    )


def native_engine_matches(result, expected_engine: str) -> bool:
    metadata = result.metadata
    if metadata.get("prediction_source") != "model":
        return False
    if expected_engine == "paddleocr":
        return metadata.get("engine") == "paddleocr"
    return metadata.get("engine") in (None, "tesseract") and str(
        metadata.get("engine_version", "")
    ).startswith("5.")


def run_samples(root: Path, pipeline: DocumentPipeline, expected_engine: str):
    rows = []
    for sample, status, data in inventory(root):
        row = {"sample": sample, "status": status}
        if data is not None:
            row["input_sha256"] = hashlib.sha256(data).hexdigest()
            try:
                result = pipeline.run(data, "hoa_don")
            except PipelineError as error:
                row.update(status="failed", error_code=error.code)
            else:
                if not native_engine_matches(result, expected_engine):
                    row.update(
                        status="invalid_engine", error_code="ENGINE_PROVENANCE_MISMATCH"
                    )
                elif not evidence_valid(result):
                    row.update(
                        status="invalid_evidence", error_code="SOURCE_EVIDENCE_INVALID"
                    )
                else:
                    row.update(
                        status="inferred", prediction=result.model_dump(mode="json")
                    )
        rows.append(row)
    return rows


def sample_coverage(rows):
    counts = Counter(row["status"] for row in rows)
    return {
        "requested": len(SAMPLE_IDS),
        "inferred": counts["inferred"],
        "status_counts": dict(counts),
        "complete": [row["sample"] for row in rows] == list(SAMPLE_IDS)
        and counts["inferred"] == len(SAMPLE_IDS),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument(
        "--engine", choices=("paddleocr", "tesseract"), default="paddleocr"
    )
    args = parser.parse_args()
    if args.output.exists():
        parser.error("Output must be a new file")
    runtime = ROOT / "runtime/paddle-cpu"
    settings = Settings(_env_file=None)
    pipeline = DocumentPipeline(
        settings.tessdata_dir,
        settings.tesseract_executable,
        config=PipelineConfig(),
        paddle_runtime=PaddleRuntime(
            runtime
            / ".venv"
            / ("Scripts/python.exe" if os.name == "nt" else "bin/python"),
            ROOT / "pipeline/paddle/recognize.py",
            runtime / "models",
            ROOT / "pipeline/paddle/models.json",
        )
        if args.engine == "paddleocr"
        else None,
    )
    dataset_root = ROOT / "data/gemini-invoices"
    rows = run_samples(dataset_root, pipeline, args.engine)
    report = {
        "source": runtime_metadata(),
        "dataset": read_manifest(dataset_root)["version"],
        "manifest_sha256": hashlib.sha256(
            (dataset_root / "manifest.json").read_bytes()
        ).hexdigest(),
        "engine": args.engine,
        "results": rows,
        "coverage": sample_coverage(rows),
        "complete": sample_coverage(rows)["complete"],
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8", newline="\n") as stream:
        stream.write(json.dumps(report, indent=2, ensure_ascii=False) + "\n")
    print(
        json.dumps(
            {
                "complete": report["complete"],
                "status": [(row["sample"], row["status"]) for row in rows],
            }
        )
    )


if __name__ == "__main__":
    main()
