import copy
import importlib.util

import pytest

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
