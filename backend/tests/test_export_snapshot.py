"""Persisted export regressions; workflow doubles are not OCR quality evidence."""

import json

import pytest
import test_product as workflow
from test_product import INVOICE, processed, revision_request
from test_product import product as product

from docintel.domain.documents import RevisionRequest
from docintel.services.documents import ProductError


def confirmed(api):
    document = processed(api)
    path = "/api/v1/documents/" + document["document_id"]
    assert api.post(path + "/confirm", json=revision_request(document)).status_code == 200
    return document, path


def exports(service, document_id):
    return [item for item in service.history(document_id).events if item.action == "exported"]


def test_snapshot_is_detached_persisted_data_without_success_event(product):
    api, _ = product
    document, path = confirmed(api)
    service = api.app.state.documents
    request = RevisionRequest(**revision_request(document))
    snapshot = service.export_snapshot(document["document_id"], request)
    assert snapshot.data.model_dump() == INVOICE
    assert not exports(service, document["document_id"])

    # A later save must not change the accepted artifact, even after it is confirmed.
    saved = api.put(
        path + "/review",
        json={
            **revision_request(document),
            "expected_status": "confirmed",
            "fields": {"seller_name": {"is_reviewed": True, "reviewed_value": "Bản mới"}},
        },
    ).json()
    assert api.post(path + "/confirm", json=revision_request(saved)).status_code == 200
    assert snapshot.revision == 1
    assert snapshot.data.model_dump() == INVOICE
    with pytest.raises(ProductError) as stale:
        service.export_snapshot(document["document_id"], request)
    assert stale.value.code == "REVISION_CONFLICT"


def test_json_keeps_reviewed_unicode_ids_zero_and_headers(product):
    api, _ = product
    document = processed(api)
    path = "/api/v1/documents/" + document["document_id"]
    values = {**INVOICE, "seller_name": "Đơn vị Nguyễn Ánh", "total_amount": 0}
    saved = api.put(
        path + "/review",
        json={
            **revision_request(document),
            "fields": {
                key: {"is_reviewed": True, "reviewed_value": value} for key, value in values.items()
            },
        },
    ).json()
    assert api.post(path + "/confirm", json=revision_request(saved)).status_code == 200
    response = api.get(path + "/export", params={"run_id": saved["run"]["run_id"], "revision": 2})
    assert response.status_code == 200
    assert response.json()["data"] == values
    assert response.json()["review_status"] == "confirmed"
    assert response.headers["content-type"] == "application/json"
    assert response.headers["cache-control"] == "no-store"
    assert response.headers["content-disposition"] == (
        f'attachment; filename="document-{document["document_id"]}-r2.json"'
    )
    assert response.headers["x-request-id"]


def test_application_snapshot_exports_all_seven_fields_from_persisted_review(product, monkeypatch):
    api, _ = product
    values = {
        "full_name": "Nguyễn Thị Ánh",
        "student_id": "0000123",
        "date_of_birth": "2005-03-12",
        "class_name": "SE-01",
        "faculty": "Công nghệ thông tin",
        "request_content": "Đề nghị cấp giấy xác nhận sinh viên",
        "request_date": "2026-12-11",
    }
    monkeypatch.setattr(workflow, "INVOICE", values)
    document = api.post(
        "/api/v1/documents",
        params={"document_type": "don_de_nghi", "data_origin": "synthetic"},
        content=workflow.image_bytes(),
    ).json()
    service = api.app.state.documents
    assert service.process_next()
    path = "/api/v1/documents/" + document["document_id"]
    document = api.get(path).json()
    saved = api.put(
        path + "/review",
        json={
            **revision_request(document),
            "fields": {
                "request_content": {"is_reviewed": True, "reviewed_value": "Đề nghị đã sửa"}
            },
        },
    ).json()
    assert api.post(path + "/confirm", json=revision_request(saved)).status_code == 200
    response = api.get(path + "/export", params={"run_id": saved["run"]["run_id"], "revision": 2})
    assert response.status_code == 200
    assert response.json()["document_type"] == "don_de_nghi"
    assert response.json()["data"] == {**values, "request_content": "Đề nghị đã sửa"}
    assert response.json()["provenance"] == {
        "data_origin": "synthetic",
        "prediction_source": "model",
    }
    assert exports(service, document["document_id"])[0].revision == 2


@pytest.mark.parametrize(
    "fault,code",
    [
        ("owner", "DOCUMENT_NOT_FOUND"),
        ("run", "STALE_RUN"),
        ("revision", "REVISION_CONFLICT"),
        ("queued", "RUN_NOT_READY"),
        ("failed", "RUN_NOT_READY"),
        ("no_revision", "RUN_NOT_READY"),
        ("draft", "NOT_CONFIRMED"),
        ("null", "VALIDATION_FAILED"),
        ("invalid", "VALIDATION_FAILED"),
    ],
)
def test_snapshot_guards_do_not_record_success(product, fault, code):
    api, _ = product
    document, _ = confirmed(api)
    service = api.app.state.documents
    document_id, run_id = document["document_id"], document["run"]["run_id"]
    with service.repository.transaction(write=True) as connection:
        if fault in ("queued", "failed"):
            connection.execute("UPDATE runs SET status=? WHERE run_id=?", (fault, run_id))
        elif fault == "no_revision":
            connection.execute("DELETE FROM revisions WHERE run_id=?", (run_id,))
        elif fault == "draft":
            connection.execute(
                "UPDATE revisions SET review_status='draft' WHERE run_id=?", (run_id,)
            )
        elif fault in ("null", "invalid"):
            fields = document["review"]["fields"]
            fields["seller_name"] = {
                "is_reviewed": True,
                "reviewed_value": None if fault == "null" else "",
            }
            # Deliberately corrupt a confirmed persisted row: export must revalidate it.
            connection.execute(
                "UPDATE revisions SET fields_json=? WHERE run_id=?", (json.dumps(fields), run_id)
            )
    scoped = service.for_owner("f" * 32) if fault == "owner" else service
    with pytest.raises(ProductError) as rejected:
        scoped.export_snapshot(
            document_id,
            RevisionRequest(
                run_id="old-run" if fault == "run" else run_id,
                expected_revision=2 if fault == "revision" else 1,
            ),
        )
    assert rejected.value.code == code
    assert rejected.value.status == (
        404 if fault == "owner" else 422 if fault in ("null", "invalid") else 409
    )
    assert not exports(service, document_id)
