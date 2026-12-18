import copy
import hashlib
import importlib.util
import json

import pytest
from document_pipeline.config import PipelineConfig

from docintel.config import ROOT
from docintel.domain.documents import DEFINITIONS
from docintel.evaluation.product import evaluate

SPEC = importlib.util.spec_from_file_location(
    "verify_ocr_pilot_receipt", ROOT / "scripts/verify_ocr_pilot_receipt.py"
)
assert SPEC and SPEC.loader
verifier = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(verifier)


@pytest.fixture
def metrics_bundle():
    kind = "hoa_don"
    fields = {item.field_id: {"status": "present", "value": "sample"} for item in DEFINITIONS[kind]}
    records = [
        {
            "sample_id": "sample",
            "document_type": kind,
            "gold": {"fields": fields},
            "prediction": {
                "fields": [{"field_id": key, "normalized_value": "sample"} for key in fields]
            },
        }
    ]
    result = evaluate(records)
    report = {**result, "by_document_type": {kind: copy.deepcopy(result)}}
    arm = {
        "metrics": verifier.counts(result["micro"]),
        "fields": {key: verifier.counts(value) for key, value in result["fields"].items()},
        "by_document_type": {kind: verifier.counts(result["micro"])},
        "document_exact_match": result["document_exact_match"],
    }
    return report, records, arm


def test_accepts_recomputed_summaries(metrics_bundle):
    verifier.verify_metrics(*metrics_bundle, "control")


@pytest.mark.parametrize("change", ["field", "type", "raw", "missing", "extra"])
def test_rejects_inaccurate_group_summaries(metrics_bundle, change):
    report, records, arm = metrics_bundle
    if change == "field":
        next(iter(arm["fields"].values()))["correct"] += 1
    elif change == "type":
        arm["by_document_type"]["hoa_don"]["correct"] += 1
    elif change == "raw":
        report["by_document_type"]["hoa_don"]["micro"]["correct"] += 1
    elif change == "missing":
        arm["fields"].pop(next(iter(arm["fields"])))
    else:
        arm["by_document_type"]["unknown"] = {}
    with pytest.raises(ValueError, match="fields|by_document_type"):
        verifier.verify_metrics(report, records, arm, "control")


@pytest.fixture
def split_bundle(tmp_path):
    def write(name, content):
        (tmp_path / name).write_bytes(content)
        return hashlib.sha256(content).hexdigest()

    gold = {"sample_id": "dev-1", "fields": {"currency": {"status": "present", "value": "VND"}}}
    image_hash = write("sample.png", b"synthetic test bytes")
    label_hash = write("sample.json", json.dumps(gold).encode())
    sample = {
        "sample_id": "dev-1",
        "split": "development",
        "document_type": "hoa_don",
        "data_origin": "synthetic",
        "input_path": "sample.png",
        "input_sha256": image_hash,
        "annotation_path": "sample.json",
        "annotation_sha256": label_hash,
    }
    manifest = {
        "purpose": "model_benchmark",
        "dataset_version": "fixture",
        "samples": [sample, {**sample, "sample_id": "validation-1", "split": "validation"}],
    }
    receipt = {"split": "development", "dataset": "fixture", "unique_documents": 1}
    record = {
        "sample_id": "dev-1",
        "document_type": "hoa_don",
        "gold": gold,
        "prediction": {"metadata": {"input_sha256": image_hash}},
    }
    return manifest, receipt, record


def test_accepts_only_pinned_split_records(tmp_path, split_bundle):
    manifest, receipt, record = split_bundle
    expected = verifier.load_split(tmp_path, manifest, receipt)
    verifier.verify_split([record], expected, "control")


@pytest.mark.parametrize(
    ("change", "label"),
    [
        ("unknown", "membership"),
        ("wrong_split", "membership"),
        ("image_hash", "manifest input SHA-256"),
        ("gold", "canonical gold"),
        ("document_type", "manifest document type"),
        ("duplicate", "split count"),
    ],
)
def test_rejects_equal_but_incorrect_arms(tmp_path, split_bundle, change, label):
    manifest, receipt, record = split_bundle
    expected = verifier.load_split(tmp_path, manifest, receipt)
    if change == "unknown":
        record["sample_id"] = "unknown"
    elif change == "wrong_split":
        record["sample_id"] = "validation-1"
    elif change == "image_hash":
        record["prediction"]["metadata"]["input_sha256"] = "0" * 64
    elif change == "gold":
        record["gold"]["fields"]["currency"]["value"] = "USD"
    elif change == "document_type":
        record["document_type"] = "don_de_nghi"
    records = [record, copy.deepcopy(record)] if change == "duplicate" else [record]
    for arm in ("control", "pilot"):
        with pytest.raises(ValueError, match=label):
            verifier.verify_split(copy.deepcopy(records), expected, arm)


def test_rejects_changed_annotation_bytes(tmp_path, split_bundle):
    manifest, receipt, _ = split_bundle
    path = tmp_path / "sample.json"
    path.write_bytes(path.read_bytes() + b"\n")
    with pytest.raises(ValueError, match=r"sample\.json SHA-256"):
        verifier.load_split(tmp_path, manifest, receipt)


@pytest.mark.parametrize(
    ("pilot_scale", "case_value", "error"),
    [
        (1.0, "sample", None),
        (2.0, "sample", "paired config differences"),
        (1.0, "wrong", "receipt case sample currency pilot"),
    ],
)
def test_verify_paired_bundle(tmp_path, metrics_bundle, pilot_scale, case_value, error):
    base_report, base_records, base_arm = metrics_bundle
    receipt = {
        "split": "development",
        "dataset": "fixture",
        "manifest_sha256": "a" * 64,
        "unique_documents": 1,
        "changes_and_targets": [
            {
                "sample_id": "sample",
                "field": "currency",
                "target": True,
                "doc_type": "hoa_don",
                "gold_status": "present",
                "expected": "sample",
                "control": "sample",
                "pilot": case_value,
                "control_matches": True,
                "pilot_matches": True,
                "control_evidence_ids": ["word-1"],
                "pilot_evidence_ids": ["word-1"],
            }
        ],
        "target_fix_count": 0,
        "present_regression_count": 0,
        "new_non_readable_count": 0,
    }
    expected = {"sample": ("hoa_don", "b" * 64, base_records[0]["gold"])}
    provenance = {
        "engine_version": "fixture",
        "model_revision": "fixture",
        "model_sha256": {},
        "pipeline_source_sha256": "c" * 64,
        "rules_sha256": "d" * 64,
        "source_commit": "e" * 40,
    }
    for name, psm in (("control", 6), ("pilot", 4)):
        config = {"psm": psm, "version": f"fixture-{name}"}
        if name == "pilot":
            config["scale"] = pilot_scale
        config_sha = PipelineConfig.model_validate(config).sha256
        records = copy.deepcopy(base_records)
        for field in records[0]["prediction"]["fields"]:
            field["evidence_token_ids"] = ["word-1"]
        records[0]["prediction"]["metadata"] = {
            **provenance,
            "config": config,
            "config_sha256": config_sha,
            "git_commit": provenance["source_commit"],
            "git_dirty": False,
            "prediction_source": "model",
            "input_sha256": "b" * 64,
            "elapsed_seconds": 1.0,
        }
        report = {
            **base_report,
            "run_id": name,
            "split": receipt["split"],
            "dataset_version": receipt["dataset"],
            "manifest_sha256": receipt["manifest_sha256"],
        }
        arm = {
            **base_arm,
            **provenance,
            "run_id": name,
            "config": config,
            "config_sha256": config_sha,
            "performance": {
                "median_seconds": 1.0,
                "p95_nearest_rank_seconds": 1.0,
                "max_seconds": 1.0,
            },
        }
        directory = tmp_path / f"psm{psm}"
        directory.mkdir()
        for filename, value in (("report", report), ("predictions", records)):
            content = json.dumps(value).encode()
            (directory / f"{filename}.json").write_bytes(content)
            arm[f"{filename}_sha256"] = hashlib.sha256(content).hexdigest()
        receipt[name] = arm

    if error is None:
        verifier.verify(receipt, tmp_path, expected)
    else:
        with pytest.raises(ValueError, match=error):
            verifier.verify(receipt, tmp_path, expected)
