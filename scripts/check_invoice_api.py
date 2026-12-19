"""Opt-in development check. Only synthetic images pinned by the manifest may leave the host."""

import argparse
import hashlib
import json

from docintel.adapters.gemini import read_invoice
from docintel.config import ROOT, Settings
from docintel.domain.invoice import InvoiceEdits, InvoiceMachine
from document_pipeline.errors import PipelineError

DATA = ROOT / "data/gemini-invoices"


def checked(relative: str, manifest: dict):
    raw = (DATA / relative).read_bytes()
    if hashlib.sha256(raw).hexdigest() != manifest["sha256"][relative]:
        raise ValueError("Unexpected sample checksum")
    return raw


def compare(sample, result, expected):
    machine = InvoiceMachine.model_validate(result["invoice"])
    values = InvoiceEdits.initial(machine).resolve(machine)
    values.update({f["field_id"]: f["normalized_value"] for f in result["fields"]})
    rows = values.pop("items")
    gold = expected.pop("items")
    return {
        "sample": sample,
        **result["metadata"],
        "matches": {k: values[k] == v for k, v in expected.items()},
        "rows": len(rows),
        "missing_count": max(0, len(gold) - len(rows)),
        "extra_count": max(0, len(rows) - len(gold)),
        "exact_rows": sum(a == b for a, b in zip(rows, gold, strict=False)),
        "expected_rows": len(gold),
        "total_correct": values["total_amount"] == expected["total_amount"],
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--send-synthetic", action="store_true", required=True)
    parser.add_argument("--fallback-only", action="store_true")
    parser.add_argument("samples", nargs="+", choices=["HD04", "HD09", "HD10"])
    args = parser.parse_args()
    settings = Settings()
    if args.fallback_only:
        settings = settings.model_copy(
            update={
                "gemini_model": settings.gemini_fallback_model,
                "gemini_timeout_seconds": settings.gemini_fallback_timeout_seconds,
                "gemini_fallback_model": "",
            }
        )
    if settings.gemini_error:
        raise SystemExit(settings.gemini_error)
    manifest = json.loads((DATA / "manifest.json").read_text())
    failed = False
    for sample in dict.fromkeys(args.samples):
        png = checked(f"images/{sample}.png", manifest)
        try:
            result = read_invoice(settings, png)
        except PipelineError as exc:
            print(sample, exc.code, getattr(exc, "metadata", {}))
            failed = True
            continue
        expected = json.loads(checked(f"expected/{sample}.json", manifest))["data"]
        print(json.dumps(compare(sample, result, expected)))
    return int(failed)


if __name__ == "__main__":
    raise SystemExit(main())
