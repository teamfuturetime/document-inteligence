import hashlib
from io import BytesIO

from android_session_server import DOCUMENTS, SYNTHETIC_PASSWORD
from android_source_server import source_app
from fastapi.testclient import TestClient
from PIL import Image


def test_source_fixture_keeps_images_owned_and_frame_hashes_consistent(tmp_path):
    with TestClient(source_app(tmp_path / "runtime")) as api:
        for name, color in (("alpha", (255, 0, 0)), ("beta", (0, 0, 255))):
            response = api.post(
                "/api/v1/auth/login",
                json={"username": name, "password": SYNTHETIC_PASSWORD},
                headers={"Origin": "http://localhost:5173", "X-Requested-With": "docintel"},
            )
            assert response.status_code == 200
            path = f"/api/v1/documents/{DOCUMENTS[name]}"
            detail = api.get(path).json()
            image = api.get(path + "/image")
            assert image.status_code == 200
            assert image.headers["content-type"] == "image/png"
            assert image.headers["cache-control"] == "no-store"  # Session middleware policy.
            assert hashlib.sha256(image.content).hexdigest() == detail["input_sha256"]
            with Image.open(BytesIO(image.content)) as decoded:
                assert decoded.size == (detail["image_width"], detail["image_height"]) == (120, 80)
                assert decoded.getpixel((0, 0)) == color
            other = "beta" if name == "alpha" else "alpha"
            assert api.get(f"/api/v1/documents/{DOCUMENTS[other]}/image").status_code == 404
            assert detail["run"]["status"] == "queued"  # No fabricated OCR result.
            assert detail["run"]["fields"] == detail["run"]["spans"] == []


def test_source_fixture_rejects_anonymous_source_reads(tmp_path):
    with TestClient(source_app(tmp_path / "runtime")) as api:
        assert api.get(f"/api/v1/documents/{DOCUMENTS['alpha']}/image").status_code == 401
