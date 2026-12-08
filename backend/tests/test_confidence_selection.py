"""Synthetic cached runs only; these fixtures are not model-quality evidence."""

import copy
import hashlib
import json
import subprocess
import sys

import pytest
from document_pipeline.config import PipelineConfig

from docintel.config import ROOT
from docintel.evaluation.product import evaluate


@pytest.fixture
def validation_run(tmp_path):
    manifest_path = ROOT / "data/manifests/product.json"
    manifest = json.loads(manifest_path.read_text())
    config = PipelineConfig(minimum_field_ocr_score=0.0)
    metadata = {
        "prediction_source": "model",
        "config": config.model_dump(),
        "config_sha256": config.sha256,
        "git_commit": "0" * 40,
        "git_dirty": False,
        "engine_version": "unit-fixture-not-native",
        "model_revision": "unit-fixture-not-native",
        "model_sha256": {"vie": "1" * 64, "eng": "2" * 64},
        "pipeline_source_sha256": "3" * 64,
        "rules_sha256": "4" * 64,
        "confidence_version": "unit-fixture-not-native",
    }
    records = []
    for sample in manifest["samples"]:
        if sample["split"] != "validation":
            continue
        gold = json.loads((ROOT / sample["annotation_path"]).read_text())
        records.append(
            {
                "sample_id": sample["sample_id"],
                "document_type": sample["document_type"],
                "gold": gold,
                "prediction": {
                    "metadata": {**copy.deepcopy(metadata), "input_sha256": sample["input_sha256"]},
                    "fields": [
                        {
                            "field_id": name,
                            "raw_value": str(field["value"])
                            if field["value"] is not None
                            else None,
                            "normalized_value": field["value"],
                            "observation": "found" if field["value"] is not None else "unknown",
                            "ocr_score": 0.8 if field["value"] is not None else None,
                        }
                        for name, field in gold["fields"].items()
                    ],
                },
            }
        )
    report = {
        **evaluate(records),
        "split": "validation",
        "run_id": "synthetic-selector-unit-run",
        "dataset_version": manifest["dataset_version"],
        "manifest_sha256": hashlib.sha256(manifest_path.read_bytes()).hexdigest(),
        "run_metadata": metadata,
    }
    return tmp_path, report, records, manifest


def select(run):
    path, report, records, _manifest = run
    (path / "report.json").write_text(json.dumps(report))
    (path / "predictions.json").write_text(json.dumps(records))
    output = path / "selection.json"
    result = subprocess.run(
        [
            sys.executable,
            str(ROOT / "scripts/select_confidence_policy.py"),
            "--run-dir",
            str(path),
            "--output",
            str(output),
        ],
        cwd=ROOT,
        capture_output=True,
        text=True,
        timeout=15,
        check=False,
    )
    return result, output


def test_accepts_a_complete_consistent_validation_run(validation_run):
    result, output = select(validation_run)
    assert result.returncode == 0, result.stderr
    selected = json.loads(output.read_text())
    assert selected["source_run_id"] == "synthetic-selector-unit-run"
    assert selected["selected_threshold"] == 0.0
    assert len(selected["profiles"]) == 4


def test_reports_field_support_and_loss_when_a_correct_value_is_abstained(validation_run):
    _path, _report, records, _manifest = validation_run
    field = next(
        field
        for field in records[0]["prediction"]["fields"]
        if field["normalized_value"] is not None
    )
    field["ocr_score"] = 0.3
    result, output = select(validation_run)
    assert result.returncode == 0, result.stderr
    profiles = json.loads(output.read_text())["profiles"]
    baseline, abstained = profiles[0], profiles[2]
    key = field["field_id"]
    assert baseline["correct_present"] == abstained["correct_present"] + 1
    assert baseline["fields"][key]["present"] == abstained["fields"][key]["present"]
    assert baseline["fields"][key]["correct"] == abstained["fields"][key]["correct"] + 1
    assert baseline["confidence_buckets"]["below_0.5"]["support"] == 1
    assert baseline["absent"] > 0
    assert baseline["extra_fill"] == 0


@pytest.mark.parametrize(
    "invalid",
    [
        "duplicate",
        "holdout",
        "missing",
        "manifest",
        "candidate",
        "input",
        "gold",
        "dirty",
        "fixture",
        "score",
        "count",
        "split",
    ],
)
def test_rejects_mixed_or_incomplete_validation_inputs(validation_run, invalid):
    path, report, records, manifest = validation_run
    if invalid == "duplicate":
        records.append(copy.deepcopy(records[0]))
        report["documents"] = len(records)
    elif invalid == "holdout":
        foreign = next(
            sample
            for sample in manifest["samples"]
            if sample["split"] == "test" and sample["document_type"] == records[0]["document_type"]
        )
        records[0]["sample_id"] = foreign["sample_id"]
    elif invalid == "missing":
        records.pop()
        report["documents"] = len(records)
    elif invalid == "manifest":
        report["manifest_sha256"] = "9" * 64
    elif invalid == "candidate":
        records[-1]["prediction"]["metadata"]["rules_sha256"] = "9" * 64
    elif invalid == "input":
        records[0]["prediction"]["metadata"]["input_sha256"] = "9" * 64
    elif invalid == "gold":
        field = next(iter(records[0]["gold"]["fields"].values()))
        field["value"] = "modified cached gold"
    elif invalid == "dirty":
        report["run_metadata"]["git_dirty"] = True
    elif invalid == "fixture":
        report["prediction_source"] = "fixture"
    elif invalid == "score":
        config = PipelineConfig(minimum_field_ocr_score=0.5)
        report["run_metadata"].update(config=config.model_dump(), config_sha256=config.sha256)
        for record in records:
            record["prediction"]["metadata"].update(
                config=config.model_dump(), config_sha256=config.sha256
            )
    elif invalid == "count":
        report["documents"] += 1
    else:
        report["split"] = "test"
    result, output = select((path, report, records, manifest))
    assert result.returncode == 2
    assert "Invalid validation run:" in result.stderr
    assert not output.exists()


@pytest.mark.parametrize("score", [-0.1, 1.1, float("nan"), float("inf"), True, "0.5"])
def test_rejects_invalid_cached_scores_without_touching_output(validation_run, score):
    path, _report, records, _manifest = validation_run
    records[0]["prediction"]["fields"][0]["ocr_score"] = score
    output = path / "selection.json"
    output.write_text("existing selection")
    result, _ = select(validation_run)
    assert result.returncode == 2
    assert "Invalid validation run:" in result.stderr
    assert output.read_text() == "existing selection"


@pytest.mark.parametrize("invalid", ["duplicate", "missing", "malformed"])
def test_rejects_invalid_cached_fields(validation_run, invalid):
    fields = validation_run[2][0]["prediction"]["fields"]
    if invalid == "duplicate":
        fields.append(copy.deepcopy(fields[0]))
    elif invalid == "missing":
        fields.pop()
    else:
        fields[0]["raw_value"] = []
    result, output = select(validation_run)
    assert result.returncode == 2
    assert "Invalid validation run:" in result.stderr
    assert not output.exists()


@pytest.mark.parametrize(
    "key,value",
    [
        ("git_commit", "not-a-commit"),
        ("engine_version", None),
        ("model_revision", " "),
        ("confidence_version", 123),
        ("pipeline_source_sha256", None),
        ("rules_sha256", ""),
        ("model_sha256", {}),
        ("model_sha256", {"vie": "bad"}),
    ],
)
def test_rejects_unusable_provenance(validation_run, key, value):
    _path, report, records, _manifest = validation_run
    report["run_metadata"][key] = value
    for record in records:
        record["prediction"]["metadata"][key] = value
    result, output = select(validation_run)
    assert result.returncode == 2
    assert "Invalid validation run:" in result.stderr
    assert not output.exists()


def test_rejects_missing_record_identity_even_when_report_value_is_null(validation_run):
    _path, report, records, _manifest = validation_run
    report["run_metadata"]["engine_version"] = None
    for record in records:
        del record["prediction"]["metadata"]["engine_version"]
    result, output = select(validation_run)
    assert result.returncode == 2
    assert "Invalid validation run:" in result.stderr
    assert not output.exists()


@pytest.mark.parametrize("score", [0, 1, None, "missing"])
def test_preserves_valid_baseline_and_optional_confidence(validation_run, score):
    field = validation_run[2][0]["prediction"]["fields"][0]
    if score == "missing":
        del field["ocr_score"]
    else:
        field["ocr_score"] = score
    baseline = evaluate(validation_run[2])["micro"]["correct"]
    result, output = select(validation_run)
    assert result.returncode == 0, result.stderr
    assert json.loads(output.read_text())["profiles"][0]["correct_present"] == baseline
