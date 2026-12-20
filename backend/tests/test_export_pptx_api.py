"""Persisted HTTP/snapshot/receipt transport for editable PowerPoint reports."""

from io import BytesIO

from pptx import Presentation
from test_export_docx import APPLICATION
from test_export_docx_v2 import expected
from test_export_pptx import read_sections
from test_export_xlsx_api import confirmed, query
from test_export_xlsx_v2_api import invoice_api as invoice_api
from test_export_xlsx_v2_api import receipts
from test_product import image_bytes, revision_request
from test_product import product as product

import docintel.api.documents as routes
from docintel.domain.documents import DEFINITIONS
from docintel.exporting.docx import INVOICE_HEADERS, ITEM_FIELDS
from docintel.exporting.pptx import PPTX_MEDIA_TYPE


def assert_transport(response, doc):
    assert response.status_code == 200, response.text[:100] if response.status_code != 200 else ""
    assert response.headers["content-type"] == PPTX_MEDIA_TYPE
    assert response.headers["content-disposition"] == (
        f'attachment; filename="document-{doc["document_id"]}-r{doc["review"]["revision"]}.pptx"'
    )
    assert response.headers["cache-control"] == "no-store"
    assert response.headers["x-content-type-options"] == "nosniff"
    assert response.headers["x-request-id"]
    assert response.content.startswith(b"PK")


def test_v2_download_exact_snapshot_mapping_metadata_and_existing_formats(invoice_api, monkeypatch):
    api, path, doc = invoice_api
    captured = []
    render = routes.render_pptx

    def capture(artifact):
        captured.append(artifact)
        return render(artifact)

    monkeypatch.setattr(routes, "render_pptx", capture)
    response = api.get(path + "/export/pptx", params=query(doc))
    assert_transport(response, doc)
    content = read_sections(response.content)
    artifact = api.get(path + "/export", params=query(doc)).json()
    assert captured[0].data.model_dump(mode="json") == artifact["data"]
    mapping = tuple((f.field_id, f.label) for f in DEFINITIONS["hoa_don"]) + INVOICE_HEADERS
    assert content["data"] == expected(mapping, artifact["data"])
    for index, item in enumerate(artifact["data"]["items"], 1):
        assert content[f"item:{index}"] == expected(ITEM_FIELDS, item)
    metadata = dict(content["metadata"])
    assert metadata["Mã tài liệu"] == doc["document_id"]
    assert metadata["Mã lần xử lý"] == doc["run"]["run_id"]
    assert metadata["Bản sửa đổi"] == str(doc["review"]["revision"])
    assert metadata["Thời điểm xuất"] == captured[0].exported_at.isoformat()
    for format_name in ("xlsx", "docx", "png"):
        assert api.get(path + "/export/" + format_name, params=query(doc)).status_code == 200
    assert {r["changes"]["format"] for r in receipts(api, path)} == {
        "json",
        "xlsx",
        "docx",
        "png",
        "pptx",
    }


def test_invoice_v1_download(product):
    api, _ = product
    doc, path = confirmed(api)
    response = api.get(path + "/export/pptx", params=query(doc))
    assert_transport(response, doc)
    assert len(Presentation(BytesIO(response.content)).slides) >= 2
    assert len(read_sections(response.content)["data"]) == 5
    (receipt,) = receipts(api, path)
    assert receipt["changes"] == {"format": "pptx"}


def test_openapi_publishes_pptx_binary_contract(product):
    api, _ = product
    operation = api.app.openapi()["paths"]["/api/v1/documents/{document_id}/export/{format}"]["get"]
    parameter = next(p for p in operation["parameters"] if p["name"] == "format")
    assert parameter["schema"]["enum"] == ["xlsx", "docx", "png", "pptx"]
    assert PPTX_MEDIA_TYPE in operation["responses"]["200"]["content"]


def test_application_download_has_all_seven_persisted_fields(product):
    api, _ = product
    created = api.post(
        "/api/v1/documents",
        params={"document_type": "don_de_nghi", "data_origin": "synthetic"},
        content=image_bytes(),
    )
    assert created.status_code == 202
    assert api.app.state.documents.process_next()
    path = "/api/v1/documents/" + created.json()["document_id"]
    doc = api.get(path).json()
    saved = api.put(
        path + "/review",
        json={
            **revision_request(doc),
            "fields": {
                key: {"is_reviewed": True, "reviewed_value": value}
                for key, value in APPLICATION.items()
            },
        },
    )
    assert saved.status_code == 200
    confirmed_response = api.post(path + "/confirm", json=revision_request(saved.json()))
    assert confirmed_response.status_code == 200
    doc = confirmed_response.json()
    response = api.get(path + "/export/pptx", params=query(doc))
    assert_transport(response, doc)
    mapping = tuple((f.field_id, f.label) for f in DEFINITIONS["don_de_nghi"])
    assert read_sections(response.content)["data"] == expected(mapping, APPLICATION)
