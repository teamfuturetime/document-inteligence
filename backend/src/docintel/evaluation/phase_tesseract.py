"""Native Tesseract control for the same prepared PNGs.

The CLI initializes its own model on every invocation, so this reports
request wall time and does not pretend that CLI calls share a warm model.
"""

import hashlib
import time
from pathlib import Path

from document_pipeline.config import PipelineConfig
from document_pipeline.preprocessing import PreparedImage
from document_pipeline.tesseract import probe, recognize


def profile_tesseract(prepared: Path, manifest: dict, executable: str, models: Path, rounds: int):
    config = PipelineConfig.model_validate(manifest["config"])
    if config.sha256 != manifest["config_sha256"] or rounds < 3:
        raise ValueError("Invalid profiling config or repetitions")
    started = time.perf_counter()
    metadata = probe(executable, models)
    probe_seconds = time.perf_counter() - started
    pages = []
    for row in manifest["records"]:
        if row["status"] != "prepared":
            continue
        data = (prepared / f"{row['sample']}.png").read_bytes()
        if hashlib.sha256(data).hexdigest() != row["prepared_sha256"]:
            raise ValueError("Prepared input hash mismatch")
        pages.append(
            (
                row,
                PreparedImage(
                    data, *row["source_size"], *row["processed_size"], {"rotation": config.rotation}
                ),
            )
        )
    observations = []
    for index in range(rounds + 1):
        for row, page in pages:
            started = time.perf_counter()
            tokens, native = recognize(page, models, executable, config)
            elapsed = time.perf_counter() - started
            if metadata != native:
                raise ValueError("Tesseract provenance changed")
            observations.append(
                {
                    "sample": row["sample"],
                    "round": index,
                    "phase": "first" if index == 0 else "repeat",
                    "prepared_sha256": row["prepared_sha256"],
                    "input_sha256": row["input_sha256"],
                    "request_wall_seconds": elapsed,
                    "word_count": len(tokens),
                }
            )
    return {
        "engine": "tesseract",
        "metadata": metadata,
        "probe_wall_seconds": probe_seconds,
        "persistent_model": False,
        "observations": observations,
    }
