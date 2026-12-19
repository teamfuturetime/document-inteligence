"""Ensure packaged fonts work from an installed wheel, outside the checkout."""

import os
import shutil
import subprocess
import sys

from docintel.config import ROOT


def test_installed_wheel_contains_licensed_font_resources(tmp_path):
    uv = shutil.which("uv")
    assert uv, "The repository's pinned uv build tool must be on PATH"
    wheels = tmp_path / "wheels"
    subprocess.run(
        [uv, "build", str(ROOT / "backend"), "--wheel", "--out-dir", str(wheels)],
        check=True,
        capture_output=True,
        text=True,
    )
    (wheel,) = wheels.glob("docintel-*.whl")
    target = tmp_path / "installed"
    subprocess.run(
        [uv, "pip", "install", "--target", str(target), "--no-deps", str(wheel)],
        check=True,
        capture_output=True,
        text=True,
    )
    code = """
import hashlib, json, sys
from io import BytesIO
from pathlib import Path
from importlib.resources import files
from PIL import ImageFont
sys.path.insert(0, sys.argv[1])
import docintel
assert Path(docintel.__file__).is_relative_to(Path(sys.argv[1]))
root = files('docintel.exporting').joinpath('fonts')
manifest = json.loads(root.joinpath('manifest.json').read_text(encoding='utf8'))
license_hash = hashlib.sha256(root.joinpath('OFL.txt').read_bytes()).hexdigest()
assert license_hash == manifest['license_sha256']
for style in ('regular', 'bold'):
    item = manifest['fonts'][style]
    data = root.joinpath(item['file']).read_bytes()
    assert hashlib.sha256(data).hexdigest() == item['sha256']
    assert ImageFont.truetype(BytesIO(data), 32).getname() == ('Noto Sans', style.title())
assert root.joinpath('README.md').is_file()
from docintel.exporting.png_fonts import load_fonts
assert set(load_fonts()) == {'title', 'label', 'value', 'metadata'}
"""
    subprocess.run(
        [sys.executable, "-c", code, str(target)],
        cwd=tmp_path,
        env={**os.environ, "PYTHONUTF8": "1"},
        check=True,
        capture_output=True,
        text=True,
    )
