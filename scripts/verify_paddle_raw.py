"""Native raw Paddle smoke check on explicitly pinned synthetic input images."""

import argparse
import hashlib
import io
import json
import os
import time
from pathlib import Path

from docintel.config import ROOT
from document_pipeline.config import PipelineConfig
from document_pipeline.paddle import PaddleRuntime, recognize_raw
from document_pipeline.paddle_assets import file_sha256
from document_pipeline.preprocessing import prepare_image
from document_pipeline.provenance import runtime_metadata
from PIL import Image


def main() -> None:
    runtime_root = ROOT / "runtime/paddle-cpu"
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if args.output.exists():
        parser.error("Output must be a new file")
    runtime = PaddleRuntime(
        runtime_root
        / ".venv"
        / ("Scripts/python.exe" if os.name == "nt" else "bin/python"),
        ROOT / "pipeline/paddle/recognize.py",
        runtime_root / "models",
        ROOT / "pipeline/paddle/models.json",
    )
    data_root = ROOT / "data/gemini-invoices"
    manifest = json.loads((data_root / "manifest.json").read_bytes())
    config = PipelineConfig()
    results = []
    for name in ("HD04", "HD10", "blank-generated"):
        if name == "blank-generated":
            buffer = io.BytesIO()
            Image.new("RGB", (600, 500), "white").save(buffer, format="PNG")
            data = buffer.getvalue()
        else:
            filename = f"images/{name}.png"
            path = data_root / filename
            if file_sha256(path) != manifest["sha256"][filename]:
                raise ValueError(f"Sample hash mismatch: {name}")
            data = path.read_bytes()
        page = prepare_image(data, config)
        started = time.monotonic()
        result, metadata = recognize_raw(page, runtime, config.timeout_seconds)
        if name == "blank-generated" and result.lines:
            raise AssertionError("Blank sample unexpectedly produced text")
        if name != "blank-generated" and not result.lines:
            raise AssertionError(f"No recognized lines: {name}")
        results.append(
            {
                "sample": name,
                "input_sha256": hashlib.sha256(data).hexdigest(),
                "line_count": len(result.lines),
                "scored_lines": sum(
                    line.confidence is not None for line in result.lines
                ),
                "elapsed_seconds": time.monotonic() - started,
                "preprocessing": page.metadata,
                "config_sha256": config.sha256,
                "metadata": metadata,
            }
        )
    args.output.parent.mkdir(parents=True, exist_ok=True)
    report = {
        "source": runtime_metadata(),
        "prediction_source": "model",
        "results": results,
    }
    args.output.write_text(
        json.dumps(report, indent=2) + "\n", encoding="utf-8", newline="\n"
    )
    print(
        json.dumps(
            {
                "status": "passed",
                "samples": [(r["sample"], r["line_count"]) for r in results],
            }
        )
    )


if __name__ == "__main__":
    main()
