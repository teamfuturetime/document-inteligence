import copy
import hashlib
import importlib.util
import io
import json

import pytest
from document_pipeline.config import PipelineConfig
from PIL import Image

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
    image = io.BytesIO()
    Image.new("RGB", (10, 20), "white").save(image, format="PNG")
    image_hash = write("sample.png", image.getvalue())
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
        "prediction": {
            "image_width": 10,
            "image_height": 20,
            "metadata": {"input_sha256": image_hash},
            "fields": [{"field_id": field.field_id} for field in DEFINITIONS["hoa_don"]],
        },
    }
    return manifest, receipt, record


def test_accepts_only_pinned_split_records(tmp_path, split_bundle):
    manifest, receipt, record = split_bundle
    expected = verifier.load_split(tmp_path, manifest, receipt)
    verifier.verify_split([record], expected, "control")


def test_source_dimensions_follow_exif_orientation(tmp_path, split_bundle):
    manifest, receipt, record = split_bundle
    image = Image.new("RGB", (10, 20), "white")
    exif = image.getexif()
    exif[274] = 6
    content = io.BytesIO()
    image.save(content, format="JPEG", exif=exif)
    path = tmp_path / "sample.jpg"
    path.write_bytes(content.getvalue())
    sample = manifest["samples"][0]
    sample["input_path"] = path.name
    sample["input_sha256"] = hashlib.sha256(content.getvalue()).hexdigest()
    record["prediction"]["metadata"]["input_sha256"] = sample["input_sha256"]
    record["prediction"].update(image_width=20, image_height=10)
    verifier.verify_split([record], verifier.load_split(tmp_path, manifest, receipt), "control")


@pytest.mark.parametrize(
    ("change", "label"),
    [
        ("unknown", "membership"),
        ("wrong_split", "membership"),
        ("image_hash", "manifest input SHA-256"),
        ("image_dimensions", "source image dimensions"),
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
    elif change == "image_dimensions":
        record["prediction"]["image_width"] = 11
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
    ("pilot_scale", "case_value", "tamper", "error"),
    [
        (1.0, "sample", None, None),
        (2.0, "sample", None, "paired config differences"),
        (1.0, "wrong", None, "receipt case sample currency pilot"),
        (1.0, "sample", "frame", "source frame"),
        (1.0, "sample", "frame_dimensions", "frame dimensions"),
        (1.0, "sample", "processed_dimensions", "processed dimensions"),
        (1.0, "sample", "pixel_budget", "Pixel budget exceeded"),
        (1.0, "sample", "box", "Out-of-frame token box"),
        (1.0, "sample", "non_finite_box", "Invalid token box"),
        (1.0, "sample", "duplicate_token", "duplicate token ID"),
        (1.0, "sample", "dangling_evidence", "Invalid evidence token reference"),
        (1.0, "sample", "missing_evidence", "Missing evidence for non-null field"),
        (1.0, "sample", "pixel_summary", "receipt max_processed_pixels"),
        (1.0, "sample", "token_summary", "receipt tokens_checked"),
        (1.0, "sample", "timeout_summary", "receipt timeout_documents"),
        (1.0, "sample", "excerpt_box", "token excerpt"),
        (1.0, "sample", "excerpt_missing", "Missing receipt evidence excerpt"),
        (1.0, "sample", "excerpt_duplicate", "unique excerpts"),
        (1.0, "sample", "token_stream_summary", "paired identical token streams"),
        (1.0, "sample", "duplicate_field_control", "Duplicate prediction field ID: control"),
        (1.0, "sample", "duplicate_field_pilot", "Duplicate prediction field ID: pilot"),
        (1.0, "sample", "missing_field", "prediction field schema"),
        (1.0, "sample", "unknown_field", "prediction field schema"),
    ],
)
def test_verify_paired_bundle(tmp_path, metrics_bundle, pilot_scale, case_value, tamper, error):
    base_report, base_records, base_arm = metrics_bundle
    receipt = {
        "split": "development",
        "dataset": "fixture",
        "manifest_sha256": "a" * 64,
        "unique_documents": 1,
        "paired_docs_with_identical_token_hash": 1,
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
                "control_tokens": [{"token_id": "word-1", "box": [1, 2, 3, 4]}],
                "pilot_tokens": [{"token_id": "word-1", "box": [1, 2, 3, 4]}],
            }
        ],
        "target_fix_count": 0,
        "present_regression_count": 0,
        "new_non_readable_count": 0,
    }
    expected = {"sample": ("hoa_don", "b" * 64, base_records[0]["gold"], (10, 20))}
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
            if tamper == "pixel_budget":
                config["max_image_pixels"] = 100
        config_sha = PipelineConfig.model_validate(config).sha256
        records = copy.deepcopy(base_records)
        prediction = records[0]["prediction"]
        prediction.update(
            image_width=10, image_height=20, tokens=[{"token_id": "word-1", "box": [1, 2, 3, 4]}]
        )
        for field in prediction["fields"]:
            field["evidence_token_ids"] = ["word-1"]
        if tamper == f"duplicate_field_{name}":
            currency = next(
                field for field in prediction["fields"] if field["field_id"] == "currency"
            )
            prediction["fields"].insert(0, {**currency, "normalized_value": "VND"})
        if name == "pilot" and tamper == "missing_field":
            prediction["fields"].pop()
        if name == "pilot" and tamper == "unknown_field":
            prediction["fields"].append({**prediction["fields"][0], "field_id": "unknown"})
        scale = config.get("scale", 1.0)
        prediction["metadata"] = {
            **provenance,
            "config": config,
            "config_sha256": config_sha,
            "git_commit": provenance["source_commit"],
            "git_dirty": False,
            "prediction_source": "model",
            "input_sha256": "b" * 64,
            "elapsed_seconds": 1.0,
            "preprocessing": {
                "source_frame": "exif_normalized_pixels_top_left",
                "width": 10,
                "height": 20,
                "processed_width": round(10 * scale),
                "processed_height": round(20 * scale),
                "rotation": 0,
                "scale": scale,
            },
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
                "max_processed_pixels": round(10 * scale) * round(20 * scale),
                "tokens_checked": 1,
                "timeout_documents": 0,
            },
        }
        if name == "pilot":
            frame = prediction["metadata"]["preprocessing"]
            if tamper == "frame":
                frame["source_frame"] = "pdf_raster_pixels_top_left"
            elif tamper == "frame_dimensions":
                frame["width"] = 11
            elif tamper == "processed_dimensions":
                frame["processed_height"] = 21
            elif tamper == "box":
                prediction["tokens"][0]["box"][2] = 11
            elif tamper == "non_finite_box":
                prediction["tokens"][0]["box"][2] = float("nan")
            elif tamper == "duplicate_token":
                prediction["tokens"].append(copy.deepcopy(prediction["tokens"][0]))
            elif tamper == "dangling_evidence":
                prediction["fields"][0]["evidence_token_ids"] = ["missing"]
            elif tamper == "missing_evidence":
                prediction["fields"][0]["evidence_token_ids"] = []
            elif tamper == "pixel_summary":
                arm["performance"]["max_processed_pixels"] += 1
            elif tamper == "token_summary":
                arm["performance"]["tokens_checked"] += 1
            elif tamper == "timeout_summary":
                arm["performance"]["timeout_documents"] += 1
            elif tamper == "excerpt_box":
                receipt["changes_and_targets"][0]["pilot_tokens"][0]["box"][2] = 5
            elif tamper == "excerpt_missing":
                receipt["changes_and_targets"][0]["pilot_tokens"] = []
            elif tamper == "excerpt_duplicate":
                receipt["changes_and_targets"][0]["pilot_tokens"] *= 2
            elif tamper == "token_stream_summary":
                receipt["paired_docs_with_identical_token_hash"] = 0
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
