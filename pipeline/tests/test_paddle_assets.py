import hashlib

import pytest

from document_pipeline.paddle_assets import PaddleAssetError, verify_model_files


def test_local_artifact_checks_are_fail_closed(tmp_path):
    directory = tmp_path / "detector"
    directory.mkdir()
    artifact = directory / "inference.json"
    data = b"synthetic artifact for checksum test"
    manifest = {
        "models": {
            "det": {"id": "detector", "files": {artifact.name: hashlib.sha256(data).hexdigest()}}
        }
    }
    with pytest.raises(PaddleAssetError, match="Missing Paddle artifact"):
        verify_model_files(tmp_path, manifest)
    artifact.write_bytes(b"different")
    with pytest.raises(PaddleAssetError, match="SHA-256 mismatch"):
        verify_model_files(tmp_path, manifest)
    artifact.write_bytes(data)
    assert verify_model_files(tmp_path, manifest) == {"det": directory}
