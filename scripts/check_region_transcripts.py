"""Report authorized image and selected-region annotation coverage without OCR."""

import json

from docintel.config import ROOT
from docintel.evaluation.region_transcripts import load_region_transcripts
from document_pipeline.paddle_sample_inventory import inventory


def main():
    root = ROOT / "data/gemini-invoices"
    transcripts = {
        record["sample_id"]: len(record["regions"])
        for record in load_region_transcripts(root)
    }
    rows = [
        {
            "sample": sample,
            "image_status": status,
            "annotated_regions": transcripts.get(sample, 0),
        }
        for sample, status, _ in inventory(root)
    ]
    print(
        json.dumps(
            {"samples": rows, "annotated_regions": sum(transcripts.values())}, indent=2
        )
    )


if __name__ == "__main__":
    main()
