"""Supplemental phase profile for the available manifest-verified development images."""

import argparse
import hashlib
import json
from pathlib import Path

from document_pipeline.config import PipelineConfig
from document_pipeline.provenance import runtime_metadata

from docintel.config import ROOT, Settings
from docintel.evaluation.phase_inputs import prepare_corpus
from docintel.evaluation.phase_paddle import profile_paddle
from docintel.evaluation.phase_summary import summarize_phases
from docintel.evaluation.phase_tesseract import profile_tesseract
from docintel.services.local_ocr import paddle_runtime


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--rounds", type=int, default=3)
    args = parser.parse_args()
    if args.rounds < 3 or args.output.exists():
        parser.error("Require a new output directory and at least three repeats")
    args.output.mkdir(parents=True)
    prepared = args.output / "prepared"
    manifest = prepare_corpus(ROOT / "data/gemini-invoices", prepared, PipelineConfig())
    settings = Settings(_env_file=None)
    runtime = paddle_runtime()
    tesseract = profile_tesseract(
        prepared,
        manifest,
        settings.tesseract_executable,
        settings.tessdata_dir,
        args.rounds,
    )
    paddle = profile_paddle(runtime, prepared, args.rounds)
    report = {
        "report_type": "supplemental_development_phase_profile",
        "source": runtime_metadata(),
        "prepared_manifest_sha256": hashlib.sha256(
            (prepared / "manifest.json").read_bytes()
        ).hexdigest(),
        "paddle_model_manifest_sha256": hashlib.sha256(
            runtime.manifest.read_bytes()
        ).hexdigest(),
        "paddle": paddle,
        "tesseract": tesseract,
        "summary": summarize_phases(paddle, tesseract, manifest, args.rounds),
        "limitations": [
            "Paddle persistent profile is experimental and not the product subprocess path.",
            "Tesseract request wall time includes CLI invocation and model loading; no persistent Tesseract model is measured.",
            "The existing process-tree resource benchmark is a separate observation.",
        ],
    }
    (args.output / "report.json").write_text(
        json.dumps(report, indent=2, allow_nan=False) + "\n", encoding="utf-8"
    )
    print(json.dumps(report["summary"]))


if __name__ == "__main__":
    main()
