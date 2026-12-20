"""Run paired-source development inventory using only manifest-verified image bytes."""

import argparse
import hashlib
import json
import os
from pathlib import Path

from docintel.config import ROOT
from document_pipeline.config import PipelineConfig
from document_pipeline.errors import PipelineError
from document_pipeline.paddle import PaddleRuntime
from document_pipeline.paddle_sample_inventory import inventory
from document_pipeline.provenance import runtime_metadata
from document_pipeline.service import DocumentPipeline


def run_samples(root: Path, pipeline: DocumentPipeline):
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
                row.update(status="inferred", prediction=result.model_dump(mode="json"))
        rows.append(row)
    return rows


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if args.output.exists():
        parser.error("Output must be a new file")
    runtime = ROOT / "runtime/paddle-cpu"
    pipeline = DocumentPipeline(
        ROOT / "runtime/models/tessdata_fast",
        config=PipelineConfig(),
        paddle_runtime=PaddleRuntime(
            runtime
            / ".venv"
            / ("Scripts/python.exe" if os.name == "nt" else "bin/python"),
            ROOT / "pipeline/paddle/recognize.py",
            runtime / "models",
            ROOT / "pipeline/paddle/models.json",
        ),
    )
    rows = run_samples(ROOT / "data/gemini-invoices", pipeline)
    report = {
        "source": runtime_metadata(),
        "dataset": "synthetic-v1",
        "results": rows,
        "complete": all(row["status"] == "inferred" for row in rows),
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )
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
