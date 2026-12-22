from document_pipeline.config import PipelineConfig

from docintel.config import ROOT
from docintel.evaluation.phase_inputs import prepare_corpus


def test_prepare_verified_corpus_retains_missing_sample_ids(tmp_path):
    output = tmp_path / "prepared"
    manifest = prepare_corpus(ROOT / "data/gemini-invoices", output, PipelineConfig())
    assert len(manifest["records"]) == 10
    assert [row["sample"] for row in manifest["records"] if row["status"] == "prepared"] == [
        "HD04",
        "HD09",
        "HD10",
    ]
    assert {file.name for file in output.glob("*.png")} == {"HD04.png", "HD09.png", "HD10.png"}
