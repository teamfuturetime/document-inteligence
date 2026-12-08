"""Prevent native workflow fixtures from silently copying holdout inputs or drifting bytes."""

import hashlib
import json

from docintel.config import ROOT


def test_native_invoice_asset_is_an_unchanged_development_input():
    samples = json.loads((ROOT / "data/manifests/product.json").read_text())["samples"]
    sample = next(item for item in samples if item["sample_id"] == "hoa_don_007")
    assert sample["split"] == "development"
    asset = ROOT / "android/app/src/androidTest/assets/synthetic-invoice.png"
    assert asset.read_bytes() == (ROOT / sample["input_path"]).read_bytes()
    assert hashlib.sha256(asset.read_bytes()).hexdigest() == sample["input_sha256"]
