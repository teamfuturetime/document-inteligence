"""DOCX HTTP transport uses the same accepted snapshot and receipt as JSON/XLSX."""

from io import BytesIO

import pytest
from docx import Document
from test_auth_api import login
from test_export_docx import rows
from test_export_docx_v2 import expected
from test_export_xlsx_api import error, query
from test_export_xlsx_v2_api import invoice_api as invoice_api
from test_export_xlsx_v2_api import receipts
from test_product import processed, revision_request
from test_product import product as product

from docintel.domain.documents import DEFINITIONS
from docintel.exporting.docx import DOCX_MEDIA_TYPE, INVOICE_HEADERS, ITEM_FIELDS


def test_docx_download_matches_persisted_json_and_xlsx_still_works(invoice_api):
    api, path, doc = invoice_api
    params = query(doc)
    response = api.get(path + "/export/docx", params=params)
    assert response.status_code == 200, response.text[:100] if response.status_code != 200 else ""
    assert response.headers["content-type"] == DOCX_MEDIA_TYPE
    assert response.headers["content-disposition"] == (
        f'attachment; filename="document-{doc["document_id"]}-r{params["revision"]}.docx"'
    )
    assert response.headers["cache-control"] == "no-store"
    assert response.headers["x-content-type-options"] == "nosniff"
    assert response.headers["x-request-id"]
    report = Document(BytesIO(response.content))
    artifact = api.get(path + "/export", params=params).json()
    mapping = tuple((f.field_id, f.label) for f in DEFINITIONS["hoa_don"]) + INVOICE_HEADERS
    assert rows(report.tables[0])[1:] == expected(mapping, artifact["data"])
    for table, item in zip(report.tables[1:-1], artifact["data"]["items"], strict=True):
        assert rows(table)[1:] == expected(ITEM_FIELDS, item)
    meta = [value for _, value in rows(report.tables[-1])[1:]]
    assert meta[:6] == [
        artifact[k] if k != "revision" else str(artifact[k])
        for k in (
            "document_type",
            "schema_version",
            "document_id",
            "run_id",
            "revision",
            "review_status",
        )
    ]
    assert meta[7:] == [
        artifact["provenance"]["data_origin"],
        artifact["provenance"]["prediction_source"],
    ]
    assert api.get(path + "/export/xlsx", params=params).status_code == 200
    assert [r["changes"]["format"] for r in receipts(api, path)] == ["xlsx", "json", "docx"]


@pytest.mark.parametrize(
    "fault,status,code",
    [
        ("run", 409, "STALE_RUN"),
        ("revision", 409, "REVISION_CONFLICT"),
        ("queued", 409, "RUN_NOT_READY"),
        ("draft", 409, "NOT_CONFIRMED"),
        ("invalid", 422, "VALIDATION_FAILED"),
    ],
)
@pytest.mark.parametrize("format_name", ["docx", "png", "pptx"])
def test_binary_snapshot_guards_stop_before_renderer(
    invoice_api, monkeypatch, fault, status, code, format_name
):
    import json

    import docintel.api.documents as routes

    api, path, doc = invoice_api
    params = query(doc)
    repository = api.app.state.documents.repository
    with repository.transaction(write=True) as connection:
        if fault == "queued":
            connection.execute(
                "UPDATE runs SET status='queued' WHERE run_id=?", (params["run_id"],)
            )
        elif fault == "draft":
            connection.execute(
                "UPDATE revisions SET review_status='draft' WHERE run_id=?", (params["run_id"],)
            )
        elif fault == "invalid":
            edits = doc["review"]["invoice_edits"]
            edits["header"]["tax_rate"] = {"is_reviewed": True, "reviewed_value": "bad"}
            fields = doc["review"]["fields"]
            fields["_invoice"] = edits
            connection.execute(
                "UPDATE revisions SET fields_json=? WHERE run_id=?",
                (json.dumps(fields), params["run_id"]),
            )
    if fault == "run":
        params["run_id"] = "old-run"
    elif fault == "revision":
        params["revision"] = 1

    def unexpected(*args):
        pytest.fail("Rejected DOCX request reached renderer")

    monkeypatch.setattr(routes, "render_" + format_name, unexpected)
    error(api.get(path + "/export/" + format_name, params=params), status, code)
    assert not receipts(api, path)


@pytest.mark.parametrize("invoice_api", ["session"], indirect=True)
@pytest.mark.parametrize("format_name", ["docx", "png", "pptx"])
def test_binary_owner_and_expired_session_are_not_replayed(invoice_api, monkeypatch, format_name):
    import docintel.api.documents as routes

    api, path, doc = invoice_api

    def unexpected(*args):
        pytest.fail("Unauthorized DOCX request reached renderer")

    monkeypatch.setattr(routes, "render_" + format_name, unexpected)
    login(api, "beta")
    error(api.get(path + "/export/" + format_name, params=query(doc)), 404, "DOCUMENT_NOT_FOUND")
    api.cookies.clear()
    error(api.get(path + "/export/" + format_name, params=query(doc)), 401, "AUTH_REQUIRED")


@pytest.mark.parametrize(
    "params",
    [
        {},
        {"run_id": "", "revision": 1},
        {"run_id": "x", "revision": 0},
        {"run_id": " ", "revision": 1},
    ],
)
@pytest.mark.parametrize("invoice_api", ["local"], indirect=True)
@pytest.mark.parametrize("format_name", ["docx", "png", "pptx"])
def test_binary_query_validation(invoice_api, params, format_name):
    api, path, _ = invoice_api
    error(api.get(path + "/export/" + format_name, params=params), 422, "INVALID_REQUEST")
    assert not receipts(api, path)


def test_docx_does_not_inherit_excel_encoded_cell_limit(product):
    api, _ = product
    doc = processed(api)
    path = "/api/v1/documents/" + doc["document_id"]
    value = "\x01" * 5462 + "CUỐI"
    saved = api.put(
        path + "/review",
        json={
            **revision_request(doc),
            "fields": {"seller_name": {"is_reviewed": True, "reviewed_value": value}},
        },
    )
    assert saved.status_code == 200
    doc = saved.json()
    assert api.post(path + "/confirm", json=revision_request(doc)).status_code == 200
    error(api.get(path + "/export/xlsx", params=query(doc)), 422, "EXPORT_TOO_LARGE")
    assert not receipts(api, path)
    response = api.get(path + "/export/docx", params=query(doc))
    assert response.status_code == 200
    report = Document(BytesIO(response.content))
    text = "".join(v for label, v in rows(report.tables[0]) if label.startswith("Đơn vị bán hàng"))
    assert text == r"\u0001" * 5462 + "CUỐI"
    (receipt,) = receipts(api, path)
    assert receipt["changes"] == {"format": "docx"}
