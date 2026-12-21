import hashlib
import json

import pytest
from document_pipeline.paddle_sample_inventory import inventory


def test_inventory_checks_missing_duplicate_and_tampered_inputs(tmp_path):
    root = tmp_path
    (root / "images").mkdir()
    files = {"HD01": b"first", "HD02": b"first", "HD03": b"tampered"}
    for name, value in files.items():
        (root / "images" / f"{name}.png").write_bytes(value)
    manifest = {
        "version": "synthetic-v1",
        "sha256": {
            "images/HD01.png": hashlib.sha256(b"first").hexdigest(),
            "images/HD02.png": hashlib.sha256(b"first").hexdigest(),
            "images/HD03.png": hashlib.sha256(b"expected").hexdigest(),
            "images/HD04.png": hashlib.sha256(b"missing").hexdigest(),
        },
    }
    (root / "manifest.json").write_text(json.dumps(manifest))
    result = list(inventory(root))
    assert len(result) == 10
    assert result[:4] == [
        ("HD01", "verified", b"first"),
        ("HD02", "duplicate_image", None),
        ("HD03", "hash_mismatch", None),
        ("HD04", "missing", None),
    ]
    assert all(status == "missing" for _, status, _ in result[4:])


@pytest.mark.parametrize(
    "content",
    [
        '{"version":"unknown","sha256":{}}',
        '{"version":"synthetic-v1","sha256":{"images/HD01.png":"bad"}}',
        '{"version":"synthetic-v1","sha256":{},"sha256":{}}',
    ],
)
def test_invalid_manifest_is_rejected_before_inference(tmp_path, content):
    (tmp_path / "manifest.json").write_text(content, encoding="utf-8")
    with pytest.raises(ValueError):
        list(inventory(tmp_path))


def test_inventory_denies_unregistered_and_oversized_images(tmp_path, monkeypatch):
    from document_pipeline import paddle_sample_inventory

    monkeypatch.setattr(paddle_sample_inventory, "MAX_IMAGE_BYTES", 8)
    (tmp_path / "images").mkdir()
    (tmp_path / "images/HD01.png").write_bytes(b"unregistered")
    (tmp_path / "images/HD02.png").write_bytes(b"123456789")
    manifest = {
        "version": "synthetic-v1",
        "sha256": {"images/HD02.png": hashlib.sha256(b"123456789").hexdigest()},
    }
    (tmp_path / "manifest.json").write_text(json.dumps(manifest), encoding="utf-8")
    assert list(inventory(tmp_path))[:2] == [
        ("HD01", "unregistered_image", None),
        ("HD02", "image_too_large", None),
    ]
