"""Exercise XLSX HTTP behavior with real SQLite and synthetic inference."""

import json
import sqlite3
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
from datetime import datetime
from threading import Event

import pytest
import test_product
from fastapi.testclient import TestClient
from openpyxl.worksheet._writer import WorksheetWriter
from test_auth_api import login, processed_document
from test_auth_api import session_api as session_api
from test_export_snapshot import confirmed, exports
from test_export_xlsx import APPLICATION, workbook
from test_product import INVOICE, image_bytes, processed, revision_request
from test_product import product as product

import docintel.api.documents as routes
import docintel.services.documents as documents
from docintel.exporting.xlsx import XLSX_MEDIA_TYPE


def query(document):
    return {"run_id": document["run"]["run_id"], "revision": document["review"]["revision"]}


def error(response, status, code):
    assert response.status_code == status
    assert response.headers["content-type"] == "application/json"
    assert response.headers["cache-control"] == "no-store"
    assert response.headers["x-content-type-options"] == "nosniff"
    assert "content-disposition" not in response.headers
    body = response.json()
    assert set(body) == {"error"}
    assert set(body["error"]) == {"code", "message", "request_id"}
    assert body["error"]["code"] == code
    assert body["error"]["message"]
    assert body["error"]["request_id"] == response.headers["x-request-id"]
    assert response.headers["x-request-id"]


@pytest.mark.parametrize("kind", ["hoa_don", "don_de_nghi"])
def test_xlsx_download_and_json_regression(product, monkeypatch, kind):
    api, _ = product
    values = INVOICE if kind == "hoa_don" else APPLICATION
    monkeypatch.setattr(test_product, "INVOICE", values)
    created = api.post(
        "/api/v1/documents",
        params={"document_type": kind, "data_origin": "synthetic"},
        content=image_bytes(),
    )
    assert created.status_code == 202
    document_id = created.json()["document_id"]
    service = api.app.state.documents
    assert service.process_next()
    path = "/api/v1/documents/" + document_id
    document = api.get(path).json()
    field = "seller_name" if kind == "hoa_don" else "request_content"
    value = r"=A\u0001B"
    saved = api.put(
        path + "/review",
        json={
            **revision_request(document),
            "fields": {
                field: {"is_reviewed": True, "reviewed_value": value},
            },
        },
    )
    assert saved.status_code == 200
    assert api.post(path + "/confirm", json=revision_request(saved.json())).status_code == 200
    params = query(saved.json())
    xlsx = api.get(path + "/export/xlsx", params=params)
    assert xlsx.status_code == 200
    assert xlsx.headers["content-type"] == XLSX_MEDIA_TYPE
    assert (
        xlsx.headers["content-disposition"]
        == f'attachment; filename="document-{document_id}-r2.xlsx"'
    )
    assert xlsx.headers["cache-control"] == "no-store"
    assert xlsx.headers["x-content-type-options"] == "nosniff"
    assert xlsx.headers["x-request-id"]
    book = workbook(xlsx.content)
    fields = {**values, field: r"=A\\u0001B"}
    assert list(book["Du lieu"].values)[1] == tuple(fields.values())
    meta = dict(list(book["Thong tin"].values)[1:])
    assert (meta["document_id"], meta["run_id"], meta["revision"]) == (
        document_id,
        params["run_id"],
        2,
    )
    (receipt,) = exports(service, document_id)
    assert (receipt.run_id, receipt.revision, receipt.changes) == (
        params["run_id"],
        2,
        {"format": "xlsx"},
    )
    assert receipt.occurred_at >= datetime.fromisoformat(meta["exported_at"])
    response = api.get(path + "/export", params=params)
    assert response.status_code == 200
    assert response.headers["content-type"] == "application/json"
    assert response.headers["content-disposition"].endswith('-r2.json"')
    assert response.json()["data"] == {**values, field: value}
    assert {event.changes["format"] for event in exports(service, document_id)} == {"xlsx", "json"}


def unexpected_renderer(*args):
    pytest.fail("Rejected request reached the XLSX renderer")


@pytest.mark.parametrize(
    ("format_name", "params"),
    [
        ("xlsx", {"revision": 1}),
        ("xlsx", {"run_id": "r"}),
        ("xlsx", {"run_id": "", "revision": 1}),
        ("xlsx", {"run_id": " ", "revision": 1}),
        ("xlsx", {"run_id": "r", "revision": 0}),
        ("xlsx", {"run_id": "r", "revision": -1}),
        ("xlsx", {"run_id": "r", "revision": "1.5"}),
        *[
            (name, {"run_id": "r", "revision": 1})
            for name in ("DOCX", "PNG", "PPTX", "json", "XLSX")
        ],
    ],
)
def test_binary_request_validation(product, monkeypatch, format_name, params):
    api, _ = product
    monkeypatch.setattr(routes, "render_xlsx", unexpected_renderer)
    error(
        api.get(f"/api/v1/documents/unknown/export/{format_name}", params=params),
        422,
        "INVALID_REQUEST",
    )


def test_session_identity_and_owner(session_api, monkeypatch):
    api, _ = session_api
    state = login(api)
    headers = {"X-CSRF-Token": state["csrf_token"]}
    document = processed_document(api, state["csrf_token"])
    path = "/api/v1/documents/" + document["document_id"]
    assert (
        api.post(path + "/confirm", json=revision_request(document), headers=headers).status_code
        == 200
    )
    target = path + "/export/xlsx"
    assert api.get(target, params=query(document)).status_code == 200
    service = api.app.state.documents
    owner = service.for_owner(state["user"]["id"])
    monkeypatch.setattr(routes, "render_xlsx", unexpected_renderer)
    assert api.post("/api/v1/auth/logout", headers=headers).status_code == 204
    error(api.get(target, params=query(document)), 401, "AUTH_REQUIRED")
    login(api, "beta")
    error(api.get(target, params={"run_id": "wrong", "revision": 2}), 404, "DOCUMENT_NOT_FOUND")
    assert len(exports(owner, document["document_id"])) == 1


@pytest.mark.parametrize(
    ("fault", "status", "code"),
    [
        ("run", 409, "STALE_RUN"),
        ("revision", 409, "REVISION_CONFLICT"),
        ("queued", 409, "RUN_NOT_READY"),
        ("draft", 409, "NOT_CONFIRMED"),
        ("invalid", 422, "VALIDATION_FAILED"),
        ("reviewed-null", 422, "VALIDATION_FAILED"),
    ],
)
@pytest.mark.parametrize("format_name", ["xlsx", "png"])
def test_persisted_guards(product, monkeypatch, fault, status, code, format_name):
    api, _ = product
    document = processed(api)
    path = "/api/v1/documents/" + document["document_id"]
    params = query(document)
    service = api.app.state.documents
    if fault != "draft":
        assert api.post(path + "/confirm", json=revision_request(document)).status_code == 200
    with service.repository.transaction(write=True) as connection:
        if fault == "queued":
            connection.execute(
                "UPDATE runs SET status='queued' WHERE run_id=?", (params["run_id"],)
            )
        elif fault in ("invalid", "reviewed-null"):
            fields = document["review"]["fields"]
            fields["seller_name"] = {
                "is_reviewed": True,
                "reviewed_value": None if fault == "reviewed-null" else "",
            }
            connection.execute(
                "UPDATE revisions SET fields_json=? WHERE run_id=?",
                (json.dumps(fields), params["run_id"]),
            )
    if fault == "run":
        params["run_id"] = "superseded"
    elif fault == "revision":
        params["revision"] = 2
    monkeypatch.setattr(routes, "render_" + format_name, unexpected_renderer)
    error(api.get(path + "/export/" + format_name, params=params), status, code)
    assert not exports(service, document["document_id"])


@pytest.mark.parametrize("fault", ["renderer", "encoder", "insert", "rollback", "lost-ack"])
def test_failure_has_no_attachment_and_preserves_persisted_data(product, monkeypatch, fault):
    api, _ = product
    document, path = confirmed(api)
    document_id = document["document_id"]
    service = api.app.state.documents
    before = service.detail(document_id)
    transaction = service.repository.transaction

    def fail(*args):
        raise sqlite3.OperationalError("private fault detail")

    def fail_render(*args):
        raise ValueError("private renderer detail")

    if fault == "renderer":
        monkeypatch.setattr(routes, "render_xlsx", fail_render)
    elif fault == "encoder":
        monkeypatch.setattr(WorksheetWriter, "write_rows", fail_render)
    elif fault == "insert":
        monkeypatch.setattr(documents, "event", fail)
    else:

        @contextmanager
        def break_transaction(*, write=False):
            with transaction(write=write) as connection:
                yield connection
                if write and fault == "rollback":
                    fail()
            if write and fault == "lost-ack":
                fail()

        monkeypatch.setattr(service.repository, "transaction", break_transaction)

    client = TestClient(api.app, raise_server_exceptions=False)
    try:
        response = client.get(path + "/export/xlsx", params=query(document))
    finally:
        client.close()
    error(response, 500, "INTERNAL_ERROR")
    assert "private" not in response.text
    receipts = exports(service, document_id)
    assert len(receipts) == (1 if fault == "lost-ack" else 0)
    if receipts:
        receipt = receipts[0]
        assert (receipt.run_id, receipt.revision, receipt.changes) == (
            query(document)["run_id"],
            1,
            {"format": "xlsx"},
        )
    assert service.detail(document_id) == before


@pytest.mark.parametrize(
    ("seller", "fits"),
    [
        pytest.param("\x01" * 5461 + "B", True, id="bmp-boundary"),
        pytest.param("\x01" * 5462, False, id="bmp-overflow"),
        pytest.param("😀" * 15_000 + "\x01" * 461 + "B", True, id="utf16-boundary"),
        pytest.param("😀" * 15_000 + "\x01" * 461 + "BC", False, id="utf16-overflow"),
    ],
)
def test_persisted_text_at_xlsx_cell_limit_can_still_export_json(product, seller, fits):
    api, _ = product
    document = processed(api)
    document_id = document["document_id"]
    path = "/api/v1/documents/" + document_id
    saved = api.put(
        path + "/review",
        json={
            **revision_request(document),
            "fields": {"seller_name": {"is_reviewed": True, "reviewed_value": seller}},
        },
    )
    assert saved.status_code == 200
    assert api.post(path + "/confirm", json=revision_request(saved.json())).status_code == 200
    params = query(saved.json())
    service = api.app.state.documents
    response = api.get(path + "/export/xlsx", params=params)
    if fits:
        assert response.status_code == 200
        cell = workbook(response.content)["Du lieu"]["C2"]
        assert cell.value == seller.replace("\x01", r"\u0001")
        assert len(cell.value.encode("utf-16-le")) // 2 == 32767
        (receipt,) = exports(service, document_id)
        assert receipt.changes == {"format": "xlsx"}
    else:
        error(response, 422, "EXPORT_TOO_LARGE")
        assert "JSON" in response.json()["error"]["message"]
        assert not exports(service, document_id)
    response = api.get(path + "/export", params=params)
    assert response.status_code == 200
    artifact = response.json()
    assert (artifact["document_id"], artifact["run_id"], artifact["revision"]) == (
        document_id,
        params["run_id"],
        params["revision"],
    )
    assert artifact["review_status"] == "confirmed"
    assert artifact["data"]["seller_name"] == seller
    assert {item.changes["format"] for item in exports(service, document_id)} == (
        {"xlsx", "json"} if fits else {"json"}
    )


@pytest.mark.parametrize("mutation", ["save", "reprocess"])
@pytest.mark.parametrize("format_name", ["xlsx", "docx", "png", "pptx"])
def test_snapshot_render_releases_connection_and_keeps_receipt(
    product, monkeypatch, mutation, format_name
):
    api, _ = product
    document, path = confirmed(api)
    service = api.app.state.documents
    transaction = service.repository.transaction
    render = getattr(routes, "render_" + format_name)
    accepted = []
    entered, release = Event(), Event()
    active = set()

    @contextmanager
    def track_transaction(*, write=False):
        marker = object()
        with transaction(write=write) as connection:
            active.add(marker)
            try:
                yield connection
            finally:
                active.remove(marker)

    def hold(artifact):
        assert not active
        accepted.append(artifact.model_dump(mode="json"))
        entered.set()
        assert release.wait(10)
        return render(artifact)

    monkeypatch.setattr(service.repository, "transaction", track_transaction)
    monkeypatch.setattr(routes, "render_" + format_name, hold)
    target, params = path + "/export/" + format_name, query(document)
    with ThreadPoolExecutor(max_workers=2) as pool:
        pending = pool.submit(api.get, target, params=params)
        try:
            assert entered.wait(5)
            assert pool.submit(api.get, "/api/v1/health").result(timeout=5).status_code == 200
            assert not exports(service, document["document_id"])
            if mutation == "save":
                change = pool.submit(
                    api.put,
                    path + "/review",
                    json={
                        **revision_request(document),
                        "expected_status": "confirmed",
                        "fields": {
                            "seller_name": {"is_reviewed": True, "reviewed_value": "Bản mới"},
                        },
                    },
                ).result(timeout=5)
                assert change.status_code == 200
                code = "REVISION_CONFLICT"
            else:
                change = pool.submit(
                    api.post, path + "/runs", json={"expected_run_id": params["run_id"]}
                ).result(timeout=5)
                assert change.status_code == 202
                code = "STALE_RUN"
            error(pool.submit(api.get, target, params=params).result(timeout=5), 409, code)
        finally:
            release.set()
        response = pending.result(timeout=5)
    assert response.status_code == 200
    assert response.headers["content-disposition"].endswith(f'-r1.{format_name}"')
    if format_name == "xlsx":
        book = workbook(response.content)
        assert list(book["Du lieu"].values)[1] == tuple(INVOICE.values())
        info = dict(list(book["Thong tin"].values)[1:])
        assert (info["run_id"], info["revision"]) == (params["run_id"], 1)
    elif format_name == "docx":
        from io import BytesIO

        from docx import Document
        from test_export_docx import rows

        report = Document(BytesIO(response.content))
        assert [value for _, value in rows(report.tables[0])[1:]] == [
            str(v) for v in INVOICE.values()
        ]
        meta = dict(rows(report.tables[-1])[1:])
        assert (meta["Mã lần xử lý"], meta["Bản sửa đổi"]) == (params["run_id"], "1")
    elif format_name == "pptx":
        from test_export_pptx import read_sections

        content = read_sections(response.content)
        assert [value for _, value in content["data"]] == [str(v) for v in INVOICE.values()]
        meta = dict(content["metadata"])
        assert (meta["Mã lần xử lý"], meta["Bản sửa đổi"]) == (params["run_id"], "1")
    else:
        from io import BytesIO

        from PIL import Image

        with Image.open(BytesIO(response.content)) as image:
            assert image.width == 1600 and image.height <= 10000
        assert accepted[0]["data"] == INVOICE
        assert (accepted[0]["run_id"], accepted[0]["revision"]) == (params["run_id"], 1)
    (receipt,) = exports(service, document["document_id"])
    assert (receipt.run_id, receipt.revision, receipt.changes) == (
        params["run_id"],
        1,
        {"format": format_name},
    )
