"""Native Paddle invoice upload, persisted review, explicit null and JSON export."""

import io
import json
import tempfile
import time
from pathlib import Path

from docintel.api.app import create_app
from docintel.config import ROOT, Settings
from fastapi.testclient import TestClient
from PIL import Image


def media_cases():
    source = ROOT / "data/gemini-invoices/images/HD09.png"
    yield "HD09.png", source.read_bytes()
    with Image.open(source) as image:
        for media, suffix in (("JPEG", "jpg"), ("PDF", "pdf")):
            buffer = io.BytesIO()
            image.convert("RGB").save(buffer, format=media)
            yield f"HD09.{suffix}", buffer.getvalue()


def wait_for_run(api, document_id):
    deadline = time.monotonic() + 60
    while time.monotonic() < deadline:
        detail = api.get(f"/api/v1/documents/{document_id}").json()
        if detail["run"]["status"] in {"succeeded", "failed", "unavailable"}:
            return detail
        time.sleep(0.1)
    raise AssertionError("Worker deadline")


def check(response, status=200):
    assert response.status_code == status, response.text
    return response.json()


def verify_review(api, path, detail):
    run_id = detail["run"]["run_id"]
    values = {
        "invoice_number": "00009",
        "invoice_date": "2026-12-12",
        "seller_name": "Cửa hàng Mẫu",
        "total_amount": 99000,
        "currency": "VND",
    }
    fields = {
        key: {"is_reviewed": True, "reviewed_value": value}
        for key, value in values.items()
    }
    saved = check(
        api.put(
            path + "/review",
            json={"run_id": run_id, "expected_revision": 1, "fields": fields},
        )
    )
    check(
        api.put(
            path + "/review",
            json={"run_id": run_id, "expected_revision": 1, "fields": fields},
        ),
        409,
    )
    cleared = check(
        api.put(
            path + "/review",
            json={
                "run_id": run_id,
                "expected_revision": saved["review"]["revision"],
                "fields": {
                    "seller_name": {"is_reviewed": True, "reviewed_value": None}
                },
            },
        )
    )
    assert check(api.get(path))["review"]["effective_data"]["seller_name"] is None
    check(
        api.post(
            path + "/confirm",
            json={"run_id": run_id, "expected_revision": cleared["review"]["revision"]},
        ),
        422,
    )
    restored = check(
        api.put(
            path + "/review",
            json={
                "run_id": run_id,
                "expected_revision": cleared["review"]["revision"],
                "fields": {"seller_name": fields["seller_name"]},
            },
        )
    )
    confirmed = check(
        api.post(
            path + "/confirm",
            json={
                "run_id": run_id,
                "expected_revision": restored["review"]["revision"],
            },
        )
    )
    exported = check(
        api.get(
            path + "/export",
            params={"run_id": run_id, "revision": confirmed["review"]["revision"]},
        )
    )
    assert exported["data"] == values
    assert exported["run_id"] == run_id
    assert exported["revision"] == confirmed["review"]["revision"]
    assert check(api.get(path))["run"] == detail["run"]


def main():
    rows = []
    with tempfile.TemporaryDirectory(prefix="paddle-native-246-") as directory:
        settings = Settings(
            _env_file=None,
            runtime_dir=Path(directory),
            provider_mode="paddleocr",
            gemini_enabled=False,
        )
        with TestClient(create_app(settings)) as api:
            assert check(api.get("/api/v1/readiness"))["provider_mode"] == "paddleocr"
            for name, data in media_cases():
                created = check(
                    api.post(
                        "/api/v1/documents",
                        params={
                            "document_type": "hoa_don",
                            "data_origin": "synthetic",
                            "filename": name,
                        },
                        content=data,
                    ),
                    202,
                )
                detail = wait_for_run(api, created["document_id"])
                run = detail["run"]
                assert run["status"] == "succeeded", run.get("error_code")
                assert run["metadata"]["engine"] == "paddleocr"
                assert run["spans"]
                preview = api.get(f"/api/v1/documents/{created['document_id']}/image")
                assert preview.status_code == 200
                with Image.open(io.BytesIO(preview.content)) as image:
                    assert image.size == (detail["image_width"], detail["image_height"])

                assert run["metadata"]["evidence_granularity"] == "line"
                assert len(run["fields"]) == 5
                spans = {span["span_id"] for span in run["spans"]}
                assert len(spans) == len(run["spans"])
                for span in run["spans"]:
                    x0, y0, x1, y1 = span["box"]
                    assert 0 <= x0 < x1 <= detail["image_width"]
                    assert 0 <= y0 < y1 <= detail["image_height"]
                for field in run["fields"]:
                    assert set(field["evidence_span_ids"]) <= spans
                    if field["normalized_value"] is not None:
                        assert field["evidence_span_ids"]
                verify_review(
                    api, f"/api/v1/documents/{created['document_id']}", detail
                )
                rows.append(
                    {
                        "media": name,
                        "status": "passed",
                        "evidence_spans": len(run["spans"]),
                    }
                )
    print(json.dumps({"status": "passed", "results": rows}))


if __name__ == "__main__":
    main()
