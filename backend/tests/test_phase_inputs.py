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


def test_isolated_prepared_reader_rejects_tampered_image(tmp_path):
    import importlib.util

    import pytest

    spec = importlib.util.spec_from_file_location(
        "phase_input", ROOT / "pipeline/paddle/phase_input.py"
    )
    assert spec and spec.loader
    reader = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(reader)
    output = tmp_path / "prepared"
    prepare_corpus(ROOT / "data/gemini-invoices", output, PipelineConfig())
    assert len(reader.load_prepared(output)) == 3
    image = output / "HD04.png"
    image.write_bytes(image.read_bytes() + b"altered")
    with pytest.raises(ValueError, match="hash mismatch"):
        reader.load_prepared(output)
