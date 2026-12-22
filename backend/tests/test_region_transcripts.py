import hashlib
import json
import shutil

import pytest

from docintel.config import ROOT
from docintel.evaluation.region_transcripts import load_region_transcripts


def test_pinned_region_transcripts_are_valid_and_cover_only_three_images():
    records = load_region_transcripts(ROOT / "data/gemini-invoices")
    assert [record["sample_id"] for record in records] == ["HD04", "HD09", "HD10"]
    assert [len(record["regions"]) for record in records] == [7, 7, 9]


def test_altered_region_hash_is_rejected(tmp_path):
    source = ROOT / "data/gemini-invoices"
    shutil.copytree(source, tmp_path / "dataset")
    root = tmp_path / "dataset"
    transcript = root / "transcripts/HD04.json"
    transcript.write_bytes(transcript.read_bytes() + b" ")
    with pytest.raises(ValueError, match="Transcript hash mismatch"):
        load_region_transcripts(root)


def test_out_of_bounds_region_is_rejected_even_with_new_transcript_hash(tmp_path):
    shutil.copytree(ROOT / "data/gemini-invoices", tmp_path / "dataset")
    root = tmp_path / "dataset"
    transcript = root / "transcripts/HD04.json"
    record = json.loads(transcript.read_bytes())
    record["regions"][0]["box"][2] = 9999
    transcript.write_text(json.dumps(record), encoding="utf-8")
    manifest_path = root / "transcripts/manifest.json"
    manifest = json.loads(manifest_path.read_bytes())
    manifest["sha256"]["HD04.json"] = hashlib.sha256(transcript.read_bytes()).hexdigest()
    manifest_path.write_text(json.dumps(manifest), encoding="utf-8")
    with pytest.raises(ValueError, match="Region outside"):
        load_region_transcripts(root)


def test_duplicate_transcript_manifest_key_is_rejected(tmp_path):
    root = tmp_path / "dataset"
    shutil.copytree(ROOT / "data/gemini-invoices", root)
    manifest = root / "transcripts/manifest.json"
    manifest.write_bytes(
        manifest.read_bytes().replace(b'"version":', b'"version":"duplicate","version":', 1)
    )
    with pytest.raises(ValueError, match="Duplicate manifest key"):
        load_region_transcripts(root)


def test_transcript_manifest_rejects_untrusted_path(tmp_path):
    root = tmp_path / "dataset"
    shutil.copytree(ROOT / "data/gemini-invoices", root)
    path = root / "transcripts/manifest.json"
    manifest = json.loads(path.read_bytes())
    manifest["sha256"]["../HD04.json"] = manifest["sha256"]["HD04.json"]
    path.write_text(json.dumps(manifest), encoding="utf-8")
    with pytest.raises(ValueError, match="Invalid transcript path"):
        load_region_transcripts(root)


def test_transcript_rejects_missing_or_modified_source_image(tmp_path):
    root = tmp_path / "dataset"
    shutil.copytree(ROOT / "data/gemini-invoices", root)
    source = root / "images/HD04.png"
    source.write_bytes(source.read_bytes() + b"changed")
    with pytest.raises(ValueError, match="Transcript input hash mismatch"):
        load_region_transcripts(root)


def test_transcript_resource_budget(tmp_path, monkeypatch):
    from docintel.evaluation import region_transcripts

    root = tmp_path / "dataset"
    shutil.copytree(ROOT / "data/gemini-invoices", root)
    monkeypatch.setattr(region_transcripts, "MAX_TRANSCRIPT_BYTES", 1)
    with pytest.raises(ValueError, match="byte budget"):
        load_region_transcripts(root)
    monkeypatch.setattr(region_transcripts, "MAX_TRANSCRIPT_BYTES", 512 * 1024)
    monkeypatch.setattr(region_transcripts, "MAX_SOURCE_PIXELS", 100)
    with pytest.raises(ValueError, match="dimensions"):
        load_region_transcripts(root)


@pytest.mark.parametrize(
    "field,value,message",
    [
        ("annotation_origin", "", "provenance"),
        ("region_id", "bad ID", "region ID"),
        ("text", "line\nnext", "nonempty NFC"),
    ],
)
def test_transcript_requires_traceable_single_line_annotation(tmp_path, field, value, message):
    root = tmp_path / "dataset"
    shutil.copytree(ROOT / "data/gemini-invoices", root)
    path = root / "transcripts/HD04.json"
    record = json.loads(path.read_bytes())
    target = record if field == "annotation_origin" else record["regions"][0]
    target[field] = value
    path.write_text(json.dumps(record), encoding="utf-8")
    manifest_path = root / "transcripts/manifest.json"
    manifest = json.loads(manifest_path.read_bytes())
    manifest["sha256"]["HD04.json"] = hashlib.sha256(path.read_bytes()).hexdigest()
    manifest_path.write_text(json.dumps(manifest), encoding="utf-8")
    with pytest.raises(ValueError, match=message):
        load_region_transcripts(root)
