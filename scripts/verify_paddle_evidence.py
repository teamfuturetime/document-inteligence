"""Verify native Paddle source evidence on the pinned HD09 synthetic invoice."""

import argparse
import hashlib
import json
import os
from pathlib import Path

from docintel.config import ROOT
from document_pipeline.config import PipelineConfig
from document_pipeline.paddle import PaddleRuntime
from document_pipeline.service import DocumentPipeline
from PIL import Image, ImageDraw, ImageOps


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--scale", type=float, default=1.0)
    args = parser.parse_args()
    overlay = args.output.with_suffix(".png")
    if args.output.exists() or overlay.exists():
        parser.error("Output files must be new")
    directory = ROOT / "data/gemini-invoices"
    filename = "images/HD09.png"
    data = (directory / filename).read_bytes()
    digest = hashlib.sha256(data).hexdigest()
    manifest = json.loads((directory / "manifest.json").read_bytes())
    if digest != manifest["sha256"][filename]:
        raise ValueError("HD09 input hash mismatch")
    root = ROOT / "runtime/paddle-cpu"
    runtime = PaddleRuntime(
        root / ".venv" / ("Scripts/python.exe" if os.name == "nt" else "bin/python"),
        ROOT / "pipeline/paddle/recognize.py",
        root / "models",
        ROOT / "pipeline/paddle/models.json",
    )
    result = DocumentPipeline(
        ROOT / "runtime/models/tessdata_fast",
        config=PipelineConfig(scale=args.scale),
        paddle_runtime=runtime,
    ).run(data, "hoa_don")
    with Image.open(directory / filename) as source:
        image = ImageOps.exif_transpose(source).convert("RGB")
    assert image.size == (result.image_width, result.image_height)
    assert result.metadata["engine"] == "paddleocr"
    assert result.metadata["evidence_granularity"] == "line"
    assert result.tokens
    ids = {token.token_id for token in result.tokens}
    assert len(ids) == len(result.tokens)
    drawing = ImageDraw.Draw(image)
    for token in result.tokens:
        left, top, right, bottom = token.box
        assert 0 <= left < right <= image.width and 0 <= top < bottom <= image.height
        drawing.rectangle(token.box, outline="red", width=2)
        drawing.text((left, top), token.token_id.rsplit("-", 1)[-1], fill="blue")
    assert {field.field_id for field in result.fields} == {
        "invoice_number",
        "invoice_date",
        "seller_name",
        "total_amount",
        "currency",
    }
    for field in result.fields:
        assert set(field.evidence_token_ids) <= ids
        if field.normalized_value is not None:
            assert field.evidence_token_ids
    args.output.parent.mkdir(parents=True, exist_ok=True)
    image.save(overlay)
    args.output.write_text(
        result.model_dump_json(indent=2) + "\n", encoding="utf-8", newline="\n"
    )
    print(
        json.dumps(
            {
                "status": "passed",
                "source_size": image.size,
                "line_count": len(result.tokens),
                "present_fields": [
                    field.field_id
                    for field in result.fields
                    if field.normalized_value is not None
                ],
                "elapsed": result.metadata["elapsed_seconds"],
            }
        )
    )


if __name__ == "__main__":
    main()
