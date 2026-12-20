import hashlib
import importlib.util
import io

import pytest
from document_pipeline.paddle_assets import PaddleAssetError, verify_model_files

from docintel.config import ROOT

SPEC = importlib.util.spec_from_file_location(
    "prepare_paddle_models", ROOT / "scripts/prepare_paddle_models.py"
)
assert SPEC and SPEC.loader
setup = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(setup)


@pytest.fixture
def tiny_manifest():
    data = b"synthetic fixture, not weights"
    return {
        "publisher": "PaddlePaddle",
        "models": {
            "det": {
                "id": "test-det",
                "revision": "pinned-revision",
                "files": {"inference.json": hashlib.sha256(data).hexdigest()},
            }
        },
    }, data


def test_download_is_explicit_verified_and_idempotent(tmp_path, tiny_manifest, monkeypatch):
    manifest, data = tiny_manifest
    calls = []

    def transport(url, timeout):
        calls.append((url, timeout))
        return io.BytesIO(data)

    monkeypatch.setattr(setup, "urlopen", transport)
    with pytest.raises(PaddleAssetError, match="Missing"):
        verify_model_files(tmp_path, manifest)
    assert not calls
    setup.prepare(tmp_path, manifest)
    setup.prepare(tmp_path, manifest)
    assert calls == [
        ("https://huggingface.co/PaddlePaddle/test-det/resolve/pinned-revision/inference.json", 60)
    ]
    assert verify_model_files(tmp_path, manifest) == {"det": tmp_path / "test-det"}


def test_mismatched_download_is_never_published(tmp_path, tiny_manifest, monkeypatch):
    manifest, _ = tiny_manifest
    monkeypatch.setattr(setup, "urlopen", lambda *args, **kwargs: io.BytesIO(b"corrupt"))
    with pytest.raises(PaddleAssetError, match="Downloaded artifact hash mismatch"):
        setup.prepare(tmp_path, manifest)
    assert list((tmp_path / "test-det").iterdir()) == []
