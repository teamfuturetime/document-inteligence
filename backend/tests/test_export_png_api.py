"""PNG HTTP tests audit accepted draw inputs, never OCR a raster as data proof."""

from io import BytesIO

import pytest
import test_product
from PIL import Image
from test_export_docx import APPLICATION
from test_export_xlsx_api import error, query
from test_export_xlsx_v2_api import invoice_api as invoice_api
from test_export_xlsx_v2_api import receipts
from test_product import image_bytes, revision_request
from test_product import product as product

import docintel.api.documents as routes


def assert_image(response, document):
    assert response.status_code == 200, response.text[:100] if response.status_code != 200 else ""
    assert response.headers["content-type"] == "image/png"
    filename = f"document-{document['document_id']}-r{document['review']['revision']}.png"
    assert response.headers["content-disposition"] == (f'attachment; filename="{filename}"')
    assert response.headers["cache-control"] == "no-store"
    assert response.headers["x-content-type-options"] == "nosniff"
    assert response.headers["x-request-id"]
    with Image.open(BytesIO(response.content)) as image:
        image.load()
        assert image.width == 1600 and image.height <= 10000 and image.mode == "RGB"


def test_v2_png_uses_persisted_snapshot_and_keeps_other_formats(invoice_api, monkeypatch):
    api, path, document = invoice_api
    captured = []
    renderer = routes.render_png

    def capture(artifact):
        captured.append(artifact)
        return renderer(artifact)

    monkeypatch.setattr(routes, "render_png", capture)
    response = api.get(path + "/export/png", params=query(document))
    assert_image(response, document)
    artifact = api.get(path + "/export", params=query(document)).json()
    assert captured[0].data.model_dump(mode="json") == artifact["data"]
    assert captured[0].document_id == artifact["document_id"]
    assert captured[0].run_id == artifact["run_id"]
    assert captured[0].revision == artifact["revision"]
    assert captured[0].data.items[1].product_code is None
    assert api.get(path + "/export/xlsx", params=query(document)).status_code == 200
    assert api.get(path + "/export/docx", params=query(document)).status_code == 200
    events = receipts(api, path)
    assert [event["changes"]["format"] for event in events] == ["docx", "xlsx", "json", "png"]
    assert (
        events[-1]["run_id"] == captured[0].run_id
        and events[-1]["revision"] == captured[0].revision
    )


@pytest.mark.parametrize("kind", ["hoa_don", "don_de_nghi"])
def test_png_legacy_document_success(product, monkeypatch, kind):
    api, _ = product
    if kind == "don_de_nghi":
        monkeypatch.setattr(test_product, "INVOICE", APPLICATION)
    created = api.post(
        "/api/v1/documents",
        params={"document_type": kind, "data_origin": "synthetic"},
        content=image_bytes(),
    )
    assert created.status_code == 202
    assert api.app.state.documents.process_next()
    path = "/api/v1/documents/" + created.json()["document_id"]
    document = api.get(path).json()
    assert api.post(path + "/confirm", json=revision_request(document)).status_code == 200
    assert_image(api.get(path + "/export/png", params=query(document)), document)


def test_real_png_overflow_returns_safe_422_without_allocation_or_receipt(invoice_api, monkeypatch):
    api, path, document = invoice_api
    value = "W" * 16000
    saved = api.put(
        path + "/review",
        json={
            **revision_request(document),
            "expected_status": "confirmed",
            "fields": {"seller_name": {"is_reviewed": True, "reviewed_value": value}},
        },
    )
    assert saved.status_code == 200, saved.text
    confirmed = api.post(path + "/confirm", json=revision_request(saved.json()))
    assert confirmed.status_code == 200, confirmed.text
    document = confirmed.json()

    def no_allocation(*args, **kwargs):
        pytest.fail("Oversized PNG reached canvas allocation")

    monkeypatch.setattr(Image, "new", no_allocation)
    response = api.get(path + "/export/png", params=query(document))
    error(response, 422, "EXPORT_TOO_LARGE")
    assert response.json()["error"]["message"] == routes.PNG_OVERFLOW_MESSAGE
    assert not receipts(api, path)
    exported = api.get(path + "/export", params=query(document)).json()
    assert exported["data"]["seller_name"] == value
    assert exported["data"]["items"][1]["product_code"] is None
