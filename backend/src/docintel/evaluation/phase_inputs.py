"""Prepare the manifest-verified development corpus for phase profiling."""

import hashlib
import json
from pathlib import Path

from document_pipeline.config import PipelineConfig
from document_pipeline.paddle_sample_inventory import inventory
from document_pipeline.preprocessing import prepare_image


def prepare_corpus(root: Path, output: Path, config: PipelineConfig) -> dict:
    output.mkdir(parents=True, exist_ok=False)
    records = []
    for sample, status, data in inventory(root):
        record = {"sample": sample, "status": status}
        if data is not None:
            page = prepare_image(data, config)
            filename = f"{sample}.png"
            (output / filename).write_bytes(page.png)
            record.update(
                status="prepared",
                file=filename,
                input_sha256=hashlib.sha256(data).hexdigest(),
                prepared_sha256=hashlib.sha256(page.png).hexdigest(),
                source_size=[page.width, page.height],
                processed_size=[page.processed_width, page.processed_height],
            )
        records.append(record)
    manifest = {
        "version": "phase-inputs-v1",
        "config": config.model_dump(),
        "config_sha256": config.sha256,
        "records": records,
    }
    (output / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    return manifest
