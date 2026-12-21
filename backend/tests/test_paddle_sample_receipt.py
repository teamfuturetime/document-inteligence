import importlib.util
from types import SimpleNamespace

from docintel.config import ROOT

SPEC = importlib.util.spec_from_file_location(
    "run_paddle_samples", ROOT / "scripts/run_paddle_samples.py"
)
assert SPEC and SPEC.loader
runner = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(runner)


def test_evidence_requires_exact_five_fields_and_unique_ids():
    fields = [
        SimpleNamespace(field_id=name, evidence_token_ids=("line",), normalized_value="x")
        for name in ("invoice_number", "invoice_date", "seller_name", "total_amount", "currency")
    ]
    token = SimpleNamespace(token_id="line", box=(1, 1, 3, 3))
    result = SimpleNamespace(fields=fields, tokens=[token], image_width=4, image_height=4)
    assert runner.evidence_valid(result)
    result.fields = fields[:-1]
    assert not runner.evidence_valid(result)
    result.fields = fields
    result.tokens = [token, token]
    assert not runner.evidence_valid(result)


def test_evidence_rejects_unlinked_prediction_and_out_of_frame():
    fields = [
        SimpleNamespace(field_id=name, evidence_token_ids=("unknown",), normalized_value="x")
        for name in ("invoice_number", "invoice_date", "seller_name", "total_amount", "currency")
    ]
    token = SimpleNamespace(token_id="line", box=(1, 1, 3, 3))
    result = SimpleNamespace(fields=fields, tokens=[token], image_width=4, image_height=4)
    assert not runner.evidence_valid(result)
    for field in fields:
        field.evidence_token_ids = ("line",)
    token.box = (0, 0, 5, 3)
    assert not runner.evidence_valid(result)
