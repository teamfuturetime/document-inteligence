import pytest

from docintel.evaluation import field_audit as audit


def test_report_requires_exact_ordered_receipt_hashes():
    report = {"receipt_sha256": {"paddle": "a", "tesseract": "b"}}
    audit.verify_receipt_binding(report, "a", "b")
    with pytest.raises(ValueError, match="receipt hash"):
        audit.verify_receipt_binding(report, "b", "a")


@pytest.mark.parametrize(
    "key,value", [("engine", "other"), ("dataset", "other"), ("manifest_sha256", None)]
)
def test_native_header_rejects_identity_mutation(key, value):
    receipt = {"engine": "paddleocr", "dataset": "synthetic-v1", "manifest_sha256": "source"}
    audit.verify_native_header(receipt, "paddleocr", "synthetic-v1", "source")
    receipt[key] = value
    with pytest.raises(ValueError, match="mismatch"):
        audit.verify_native_header(receipt, "paddleocr", "synthetic-v1", "source")


def test_inventory_cannot_promote_missing_sample_to_inference():
    statuses = {f"HD{i:02d}": "missing" for i in range(1, 11)}
    statuses["HD04"] = "verified"
    rows = [
        {"sample": sample, "status": "inferred" if status == "verified" else status}
        for sample, status in statuses.items()
    ]
    audit.verify_inventory({"results": rows}, statuses)
    rows[0]["status"] = "inferred"
    with pytest.raises(ValueError, match="inventory"):
        audit.verify_inventory({"results": rows}, statuses)


def test_native_counts_and_completion_must_match_receipt_rows():
    receipt = {
        "results": [{"status": "inferred"}, {"status": "missing"}],
        "coverage": {
            "status_counts": {"inferred": 1, "missing": 1},
            "requested": 2,
            "inferred": 1,
            "complete": False,
        },
        "complete": False,
    }
    audit.verify_native_coverage(receipt)
    receipt["complete"] = True
    with pytest.raises(ValueError, match="completion"):
        audit.verify_native_coverage(receipt)
    receipt["complete"] = False
    receipt["coverage"]["status_counts"]["inferred"] = 2
    with pytest.raises(ValueError, match="status counts"):
        audit.verify_native_coverage(receipt)


def test_self_consistent_changed_field_outcome_and_unpaired_status_are_rejected():
    expected = [
        {"sample": "HD01", "paddle": "missing", "tesseract": "missing"},
        {
            "sample": "HD04",
            "fields": {"invoice_number": {"paddle": "correct", "tesseract": "wrong"}},
            "value_disagreements": ["invoice_number"],
        },
    ]
    from copy import deepcopy

    report = {"results": deepcopy(expected)}
    audit.verify_field_rows(report, expected)
    report["results"][1]["fields"]["invoice_number"]["paddle"] = "wrong"
    with pytest.raises(ValueError, match="HD04"):
        audit.verify_field_rows(report, expected)
    report["results"] = deepcopy(expected)
    report["results"][0]["paddle"] = "failed"
    with pytest.raises(ValueError, match="HD01"):
        audit.verify_field_rows(report, expected)


def test_comparison_coverage_rejects_falsely_complete_or_removed_unpaired_samples():
    from copy import deepcopy

    coverage = {
        "paired_count": 1,
        "paired_field_count": 5,
        "complete": False,
        "unpaired": [{"sample": "HD01"}],
    }
    report = {"paired_count": 1, "coverage": deepcopy(coverage)}
    audit.verify_comparison_coverage(report, coverage)
    report["coverage"]["unpaired"] = []
    with pytest.raises(ValueError, match="coverage mismatch"):
        audit.verify_comparison_coverage(report, coverage)


def test_summary_requires_metrics_and_disagreements():
    metrics = {"paddle": {"overall": {"correct": 1}}}
    disagreements = [{"sample": "HD04", "field": "invoice_number"}]
    report = {"metrics": metrics, "disagreements": disagreements}
    audit.verify_comparison_summary(report, metrics, disagreements)
    with pytest.raises(ValueError, match="disagreements"):
        audit.verify_comparison_summary(report, metrics, [])
    with pytest.raises(ValueError, match="metrics"):
        audit.verify_comparison_summary(report, {}, disagreements)


def test_native_coverage_checks_repeated_denominator_fields():
    receipt = {
        "results": [{"status": "missing"}],
        "coverage": {
            "status_counts": {"missing": 1},
            "requested": 1,
            "inferred": 0,
            "complete": False,
        },
        "complete": False,
    }
    audit.verify_native_coverage(receipt)
    receipt["coverage"]["inferred"] = 1
    with pytest.raises(ValueError, match="denominator"):
        audit.verify_native_coverage(receipt)


def test_end_to_end_rejects_consistent_forged_outcomes(tmp_path, monkeypatch):
    import hashlib
    import json
    from copy import deepcopy

    from document_pipeline.paddle_sample_inventory import SAMPLE_IDS, read_manifest

    from docintel.config import ROOT

    monkeypatch.syspath_prepend(str(ROOT / "scripts"))
    from compare_paddle_samples import (
        FIELDS,
        compare,
        field_disagreements,
        paired_coverage,
        summarize,
    )
    from verify_field_comparison import verify

    root = ROOT / "data/gemini-invoices"
    manifest = read_manifest(root)
    manifest_hash = hashlib.sha256((root / "manifest.json").read_bytes()).hexdigest()

    def receipt(engine):
        rows = []
        for sample in SAMPLE_IDS:
            key = f"images/{sample}.png"
            if key not in manifest["sha256"]:
                rows.append({"sample": sample, "status": "missing"})
                continue
            gold = json.loads((root / "expected" / f"{sample}.json").read_bytes())["data"]
            digest = manifest["sha256"][key]
            rows.append(
                {
                    "sample": sample,
                    "status": "inferred",
                    "input_sha256": digest,
                    "prediction": {
                        "document_type": "hoa_don",
                        "image_width": 1300,
                        "image_height": 900,
                        "metadata": {
                            "input_sha256": digest,
                            "prediction_source": "model",
                            "engine": engine,
                            "engine_version": "5.5.2",
                            "config_sha256": "a" * 64,
                            "rules_sha256": "b" * 64,
                        },
                        "fields": [
                            {"field_id": field, "normalized_value": gold[field]} for field in FIELDS
                        ],
                    },
                }
            )
        return {
            "dataset": manifest["version"],
            "manifest_sha256": manifest_hash,
            "engine": engine,
            "results": rows,
            "coverage": {
                "requested": 10,
                "inferred": 3,
                "status_counts": {"inferred": 3, "missing": 7},
                "complete": False,
            },
            "complete": False,
        }

    def write(name, data):
        path = tmp_path / name
        path.write_text(json.dumps(data), encoding="utf-8")
        return path

    paddle, tesseract = receipt("paddleocr"), receipt("tesseract")
    p, t = write("p.json", paddle), write("t.json", tesseract)
    rows = compare(paddle, tesseract, root)
    comparison = {
        "receipt_sha256": {
            "paddle": hashlib.sha256(p.read_bytes()).hexdigest(),
            "tesseract": hashlib.sha256(t.read_bytes()).hexdigest(),
        },
        "paired_count": 3,
        "coverage": paired_coverage(rows),
        "results": rows,
        "metrics": summarize(rows),
        "disagreements": field_disagreements(rows),
    }
    report = write("comparison.json", comparison)
    assert verify(root, p, t, report)["coverage"]["paired_field_count"] == 15
    forged = deepcopy(comparison)
    forged["results"][3]["fields"]["invoice_number"]["paddle"] = "wrong"
    forged["metrics"] = summarize(forged["results"])
    forged["disagreements"] = field_disagreements(forged["results"])
    with pytest.raises(ValueError, match="HD04"):
        verify(root, p, t, write("forged.json", forged))
