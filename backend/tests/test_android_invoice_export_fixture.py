from android_invoice_export_server import (
    APPLICATION_ID,
    APPLICATION_RUN,
    APPLICATION_VALUES,
    export_app,
)
from android_invoice_server import INVOICE_ID, INVOICE_RUN
from fastapi.testclient import TestClient
from test_android_library_fixture import login

from docintel.domain.documents import DocumentDetail, ProductExportArtifact


def test_export_fixture_preserves_saved_rows_and_captures_exact_response_without_ocr(tmp_path):
    with TestClient(export_app(tmp_path / "runtime")) as api:
        login(api, "alpha")
        response = api.get(f"/api/v1/documents/{INVOICE_ID}")
        detail = response.json()
        DocumentDetail.model_validate_json(response.content)
        assert detail["review"]["validation_issues"] == []
        assert detail["review"]["invoice_errors"] == []
        assert detail["run"]["metadata"]["ocr_executed"] is False
        before = api.get("/__library/stats").json()
        result = api.get(
            f"/api/v1/documents/{INVOICE_ID}/export", params={"run_id": INVOICE_RUN, "revision": 1}
        )
        assert result.status_code == 200
        artifact = ProductExportArtifact.model_validate_json(result.content)
        assert artifact.schema_version == "2.0.0"
        assert artifact.data.buyer_name == "Bên mua đã lưu 🛒"
        assert [row.product_code for row in artifact.data.items] == ["001", "001"]
        assert [row.quantity for row in artifact.data.items] == ["2.00", "1.5"]
        assert [row.line_no for row in artifact.data.items] == [1, 2]
        assert artifact.data.total_amount == artifact.data.subtotal == 0
        assert artifact.data.cash_received is None
        readback = api.get(f"/api/v1/__export225/last/{INVOICE_ID}")
        assert readback.content == result.content
        assert readback.headers["cache-control"] == "no-store"
        after = api.get("/__library/stats").json()
        for key in ("documents", "runs", "revisions", "document_writes"):
            assert before[key] == after[key]
        assert after["events"] == before["events"] + 1


def test_test_only_readback_keeps_real_session_owner_isolation(tmp_path):
    with TestClient(export_app(tmp_path / "runtime")) as api:
        path = f"/api/v1/__export225/last/{INVOICE_ID}"
        assert api.get(path).status_code == 401
        login(api, "alpha")
        assert api.get(path).status_code == 404
        assert (
            api.get(
                f"/api/v1/documents/{INVOICE_ID}/export",
                params={"run_id": INVOICE_RUN, "revision": 1},
            ).status_code
            == 200
        )
        login(api, "beta")
        assert api.get(path).status_code == 404
        assert api.get(f"/api/v1/documents/{INVOICE_ID}").status_code == 404
        assert (
            api.get(
                f"/api/v1/documents/{INVOICE_ID}/export",
                params={"run_id": INVOICE_RUN, "revision": 1},
            ).status_code
            == 404
        )


def test_application_uses_unchanged_canonical_v1_export_and_no_invoice_table(tmp_path):
    with TestClient(export_app(tmp_path / "runtime")) as api:
        login(api, "alpha")
        path = f"/api/v1/documents/{APPLICATION_ID}"
        detail = DocumentDetail.model_validate_json(api.get(path).content)
        assert detail.document_type == "don_de_nghi" and detail.run.invoice is None
        assert detail.review.review_status == "confirmed" and detail.review.validation_issues == []
        result = api.get(path + "/export", params={"run_id": APPLICATION_RUN, "revision": 1})
        assert result.status_code == 200
        artifact = ProductExportArtifact.model_validate_json(result.content)
        assert artifact.schema_version == "1.0.0"
        assert artifact.data.model_dump() == APPLICATION_VALUES
        assert "items" not in result.json()["data"]
        assert api.get(f"/api/v1/__export225/last/{APPLICATION_ID}").content == result.content
