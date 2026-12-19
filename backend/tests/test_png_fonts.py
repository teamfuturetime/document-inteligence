"""Audit bundled immutable font resources without an installed OS font."""

import hashlib
import json
from importlib.resources import files
from io import BytesIO

from PIL import ImageFont


def test_bundled_font_provenance_hashes_and_pillow_names():
    root = files("docintel.exporting").joinpath("fonts")
    manifest = json.loads(root.joinpath("manifest.json").read_text(encoding="utf8"))
    assert manifest["commit"] == "ffebf8c1ee449e544955a7e813c54f9b73848eac"
    assert manifest["license"] == "OFL-1.1"
    license_bytes = root.joinpath("OFL.txt").read_bytes()
    assert hashlib.sha256(license_bytes).hexdigest() == manifest["license_sha256"]
    assert b"SIL OPEN FONT LICENSE Version 1.1" in license_bytes
    for style in ("regular", "bold"):
        record = manifest["fonts"][style]
        payload = root.joinpath(record["file"]).read_bytes()
        assert hashlib.sha256(payload).hexdigest() == record["sha256"]
        assert manifest["commit"] in record["source_url"]
        assert record["version"].startswith("Version 2.008;")
        assert ImageFont.truetype(BytesIO(payload), 32).getname() == ("Noto Sans", style.title())
        coverage = {cp for first, last in record["unicode_ranges"] for cp in range(first, last + 1)}
        assert len(coverage) == 2840
        assert all(ord(char) in coverage for char in "Tiếng Việt Nguyễn Ánh e\u0301 0001.25000000")
        assert 0x1F600 not in coverage
