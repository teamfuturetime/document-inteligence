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


def test_runner_rejects_fixture_and_wrong_native_engine(monkeypatch):
    monkeypatch.setattr(runner, "inventory", lambda _: [("HD01", "verified", b"sample")])
    pipeline = SimpleNamespace(
        run=lambda *_: SimpleNamespace(
            metadata={"prediction_source": "model", "engine_version": "5.5.0"}
        )
    )
    result = runner.run_samples(ROOT, pipeline, "paddleocr")
    assert result[0]["status"] == "invalid_engine"
    pipeline.run = lambda *_: SimpleNamespace(
        metadata={"prediction_source": "fixture", "engine": "paddleocr"}
    )
    assert runner.run_samples(ROOT, pipeline, "paddleocr")[0]["status"] == "invalid_engine"


def test_runner_keeps_failed_and_missing_samples(monkeypatch):
    from document_pipeline.errors import PipelineError

    monkeypatch.setattr(
        runner,
        "inventory",
        lambda _: [("HD01", "verified", b"sample"), ("HD02", "missing", None)],
    )

    def fail(*_):
        raise PipelineError("PROCESSING_TIMEOUT", "timeout")

    rows = runner.run_samples(ROOT, SimpleNamespace(run=fail), "paddleocr")
    assert rows[0]["status"] == "failed"
    assert rows[0]["error_code"] == "PROCESSING_TIMEOUT"
    assert rows[1] == {"sample": "HD02", "status": "missing"}


def test_coverage_never_treats_a_partial_or_duplicate_receipt_as_complete():
    rows = [{"sample": f"HD{i:02d}", "status": "inferred"} for i in range(1, 11)]
    assert runner.sample_coverage(rows)["complete"]
    assert not runner.sample_coverage(rows[:3])["complete"]
    rows[-1] = rows[0]
    assert not runner.sample_coverage(rows)["complete"]
    rows[-1] = {"sample": "HD10", "status": "missing"}
    coverage = runner.sample_coverage(rows)
    assert coverage["inferred"] == 9
    assert coverage["status_counts"]["missing"] == 1
    assert not coverage["complete"]
