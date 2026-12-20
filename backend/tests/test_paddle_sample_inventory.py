import hashlib
import json

from document_pipeline.paddle_sample_inventory import inventory


def test_inventory_checks_missing_duplicate_and_tampered_inputs(tmp_path):
    root = tmp_path
    (root / "images").mkdir()
    files = {"HD01": b"first", "HD02": b"first", "HD03": b"tampered"}
    for name, value in files.items():
        (root / "images" / f"{name}.png").write_bytes(value)
    manifest = {
        "sha256": {
            "images/HD01.png": hashlib.sha256(b"first").hexdigest(),
            "images/HD02.png": hashlib.sha256(b"first").hexdigest(),
            "images/HD03.png": hashlib.sha256(b"expected").hexdigest(),
            "images/HD04.png": hashlib.sha256(b"missing").hexdigest(),
        }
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

