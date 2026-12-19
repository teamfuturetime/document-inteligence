"""DOCX HTTP transport uses the same accepted snapshot and receipt as JSON/XLSX."""

from io import BytesIO

from docx import Document
from test_export_docx import rows
from test_export_docx_v2 import expected
from test_export_xlsx_api import query
from test_export_xlsx_v2_api import invoice_api as invoice_api
from test_export_xlsx_v2_api import receipts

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
