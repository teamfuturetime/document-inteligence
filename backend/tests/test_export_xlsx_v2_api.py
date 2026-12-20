"""SQLite/HTTP v2 export with synthetic Google transport and explicit null review."""

import json
import sqlite3
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
from threading import Event

import pytest
from docx.document import Document as WordDocument
from fastapi.testclient import TestClient
from openpyxl.worksheet._writer import WorksheetWriter
from PIL import Image, ImageDraw
from test_auth_api import ORIGIN, PASSWORD, login
from test_export_xlsx import workbook
from test_export_xlsx_api import error, query
from test_product import image_bytes, revision_request

import docintel.api.documents as routes
import docintel.services.documents as services
from docintel.adapters import gemini
from docintel.api.app import create_app
from docintel.config import Settings
from docintel.exporting import png_fonts
from docintel.exporting.xlsx import XLSX_MEDIA_TYPE
from docintel.security import hash_password


def receipts(api, path):
    response = api.get(path + "/history")
    assert response.status_code == 200, response.text
    return [event for event in response.json()["events"] if event["action"] == "exported"]


@pytest.fixture(params=["local", "session"])
def invoice_api(request, tmp_path, monkeypatch):
    def generate(settings, png):
        assert png.startswith(b"\x89PNG")
        row = dict.fromkeys(gemini.COLUMNS)
        row.update(
            product_code="001",
            product_name="Áo mẫu",
            unit="cái",
            quantity="1,5",
            unit_price="10.000",
            discount_amount="0",
            line_amount="15.000",
        )
        data = dict.fromkeys(gemini.BASE + gemini.HEAD)
        data.update(
            invoice_number="0004",
            invoice_date="12/12/2026",
            seller_name="Mẫu",
            total_amount="30.000",
            currency="VND",
            buyer_name="Không dùng lại dự đoán",
            items=[row, row],
        )
        return {
            "candidates": [
                {"finishReason": "STOP", "content": {"parts": [{"text": json.dumps(data)}]}}
            ]
        }

    monkeypatch.setattr(gemini, "generate", generate)
    settings = Settings(
        _env_file=None,
        runtime_dir=tmp_path,
        auth_mode=request.param,
        gemini_enabled=True,
        gemini_model="gemini-test",
        gemini_models=["gemini-test"],
        gemini_api_key="synthetic-only",
        cors_origins=[ORIGIN],
    )
    with TestClient(
        create_app(settings, start_worker=False),
        base_url="https://testserver",
        raise_server_exceptions=False,
    ) as api:
        if request.param == "session":
            for username in ("alpha", "beta"):
                api.app.state.auth.identities.create_user(username, hash_password(PASSWORD))
            state = login(api)
            api.headers.update({"Origin": ORIGIN, "X-CSRF-Token": state["csrf_token"]})
        created = api.post(
            "/api/v1/documents",
            content=image_bytes(),
            params={
                "document_type": "hoa_don",
                "data_origin": "synthetic",
                "provider": "gemini",
                "send_to_google": True,
            },
        )
        assert created.status_code == 202, created.text
        assert api.app.state.documents.process_next()
        path = "/api/v1/documents/" + created.json()["document_id"]
        doc = api.get(path).json()
        assert doc["run"]["status"] == "succeeded", doc
        edits = doc["review"]["invoice_edits"]
        edits["header"]["buyer_name"] = {"is_reviewed": True, "reviewed_value": None}
        edits["rows"][1]["cells"]["product_code"] = {"is_reviewed": True, "reviewed_value": None}
        saved = api.put(
            path + "/review", json={**revision_request(doc), "fields": {}, "invoice_edits": edits}
        )
        assert saved.status_code == 200, saved.text
        confirmed = api.post(path + "/confirm", json=revision_request(saved.json()))
        assert confirmed.status_code == 200, confirmed.text
        yield api, path, confirmed.json()


def test_v2_workbook_matches_confirmed_json_and_receipt(invoice_api):
    api, path, doc = invoice_api
    response = api.get(path + "/export/xlsx", params=query(doc))
    assert response.status_code == 200, response.text[:200] if response.status_code != 200 else ""
    assert response.headers["content-type"] == XLSX_MEDIA_TYPE
    assert (
        response.headers["content-disposition"]
        == f'attachment; filename="document-{doc["document_id"]}-r2.xlsx"'
    )
    assert response.headers["cache-control"] == "no-store"
    assert response.headers["x-content-type-options"] == "nosniff"
    assert response.headers["x-request-id"]
    book = workbook(response.content)
    assert book.sheetnames == ["Du lieu", "Thong tin", "Hang hoa"]
    assert list(book["Hang hoa"].values)[1:] == [
        (1, "001", "Áo mẫu", "cái", "1.5", 10000, 0, 15000),
        (2, None, "Áo mẫu", "cái", "1.5", 10000, 0, 15000),
    ]
    info = dict(list(book["Thong tin"].values)[1:])
    assert info["schema_version"] == "2.0.0" and info["revision"] == 2
    assert info["xlsx.null.data.buyer_name"] == "true"
    assert info["xlsx.null.data.items[1].product_code"] == "true"
    assert book["Du lieu"]["J2"].value is None
    (receipt,) = receipts(api, path)
    assert (receipt["run_id"], receipt["revision"], receipt["changes"]) == (
        doc["run"]["run_id"],
        2,
        {"format": "xlsx"},
    )
    artifact = api.get(path + "/export", params=query(doc)).json()
    assert artifact["schema_version"] == "2.0.0"
    assert artifact["data"]["buyer_name"] is None
    assert artifact["data"]["items"][1]["product_code"] is None
    assert artifact["data"]["items"][0]["discount_amount"] == 0


def test_v2_overflow_returns_422_no_receipt_and_keeps_full_json(invoice_api):
    api, path, doc = invoice_api
    value = "\x01" * 5462
    saved = api.put(
        path + "/review",
        json={
            **revision_request(doc),
            "expected_status": "confirmed",
            "fields": {"seller_name": {"is_reviewed": True, "reviewed_value": value}},
        },
    )
    assert saved.status_code == 200, saved.text
    confirmed = api.post(path + "/confirm", json=revision_request(saved.json()))
    assert confirmed.status_code == 200, confirmed.text
    response = api.get(path + "/export/xlsx", params=query(confirmed.json()))
    error(response, 422, "EXPORT_TOO_LARGE")
    assert not receipts(api, path)
    artifact = api.get(path + "/export", params=query(confirmed.json())).json()
    assert artifact["schema_version"] == "2.0.0"
    assert artifact["data"]["seller_name"] == value
    assert artifact["data"]["items"][1]["product_code"] is None


@pytest.mark.parametrize(
    ("format_name", "fault"),
    [
        (format_name, fault)
        for format_name in ("xlsx", "docx", "png", "pptx")
        for fault in ("renderer", "encoder", "insert", "rollback", "lost-ack")
    ]
    + [("png", "draw")]
    + [
        (format_name, fault)
        for format_name in ("png", "pptx")
        for fault in ("font-missing", "font-corrupt")
    ],
)
def test_v2_failure_does_not_publish_attachment(invoice_api, monkeypatch, fault, format_name):
    api, path, doc = invoice_api
    before = api.get(path).json()
    repository = api.app.state.documents.repository
    transaction = repository.transaction

    def fail(*args, **kwargs):
        raise sqlite3.OperationalError("synthetic private fault")

    if fault == "renderer":
        monkeypatch.setattr(routes, "render_" + format_name, fail)
    elif fault == "encoder":
        if format_name == "docx":
            monkeypatch.setattr(WordDocument, "save", fail)
        elif format_name == "pptx":
            from pptx.presentation import Presentation

            monkeypatch.setattr(Presentation, "save", fail)
        elif format_name == "png":
            monkeypatch.setattr(Image.Image, "save", fail)
        else:
            monkeypatch.setattr(WorksheetWriter, "write_rows", fail)
    elif fault == "insert":
        monkeypatch.setattr(services, "event", fail)
    elif fault == "draw":
        monkeypatch.setattr(ImageDraw.ImageDraw, "text", fail)
    elif fault.startswith("font-"):
        read = png_fonts._read_bytes

        def broken(name):
            if name.endswith(".ttf"):
                if fault == "font-missing":
                    raise FileNotFoundError("synthetic private font path")
                return b"corrupt font"
            return read(name)

        monkeypatch.setattr(png_fonts, "_read_bytes", broken)
    else:

        @contextmanager
        def break_transaction(*, write=False):
            with transaction(write=write) as connection:
                yield connection
                if write and fault == "rollback":
                    fail()
            if write and fault == "lost-ack":
                fail()

        monkeypatch.setattr(repository, "transaction", break_transaction)
    response = api.get(path + "/export/" + format_name, params=query(doc))
    error(response, 500, "INTERNAL_ERROR")
    assert "private" not in response.text
    events = receipts(api, path)
    assert len(events) == (1 if fault == "lost-ack" else 0)
    if events:
        assert (events[0]["run_id"], events[0]["revision"], events[0]["changes"]) == (
            doc["run"]["run_id"],
            2,
            {"format": format_name},
        )
    assert api.get(path).json() == before


@pytest.mark.parametrize("invoice_api", ["session"], indirect=True)
def test_v2_session_rejects_foreign_owner(invoice_api):
    api, path, doc = invoice_api
    state = login(api, "beta")
    api.headers["X-CSRF-Token"] = state["csrf_token"]
    error(api.get(path + "/export/xlsx", params=query(doc)), 404, "DOCUMENT_NOT_FOUND")
    api.cookies.clear()
    error(api.get(path + "/export/xlsx", params=query(doc)), 401, "AUTH_REQUIRED")


@pytest.mark.parametrize("invoice_api", ["local"], indirect=True)
@pytest.mark.parametrize("format_name", ["xlsx", "docx", "png", "pptx"])
def test_v2_accepted_items_and_receipt_survive_a_new_persisted_revision(
    invoice_api, monkeypatch, format_name
):
    api, path, doc = invoice_api
    render = getattr(routes, "render_" + format_name)
    accepted = []
    entered, release = Event(), Event()

    def hold(artifact):
        accepted.append(artifact.model_dump(mode="json"))
        entered.set()
        assert release.wait(10)
        return render(artifact)

    monkeypatch.setattr(routes, "render_" + format_name, hold)
    with ThreadPoolExecutor(max_workers=2) as pool:
        pending = pool.submit(api.get, path + "/export/" + format_name, params=query(doc))
        try:
            assert entered.wait(5)
            edits = doc["review"]["invoice_edits"]
            edits["rows"][0]["cells"]["quantity"] = {"is_reviewed": True, "reviewed_value": "2.5"}
            edits["rows"][1]["cells"]["product_code"] = {
                "is_reviewed": True,
                "reviewed_value": "009",
            }
            changed = api.put(
                path + "/review",
                json={
                    **revision_request(doc),
                    "expected_status": "confirmed",
                    "fields": {},
                    "invoice_edits": edits,
                },
            )
            assert changed.status_code == 200, changed.text
            error(
                api.get(path + "/export/" + format_name, params=query(doc)),
                409,
                "REVISION_CONFLICT",
            )
        finally:
            release.set()
        response = pending.result(timeout=5)
    assert response.status_code == 200
    if format_name == "xlsx":
        book = workbook(response.content)
        assert book["Hang hoa"]["E2"].value == "1.5"
        assert book["Hang hoa"]["B3"].value is None
        assert dict(list(book["Thong tin"].values)[1:])["revision"] == 2
    elif format_name == "docx":
        from io import BytesIO

        from docx import Document
        from test_export_docx import rows

        report = Document(BytesIO(response.content))
        assert ("Số lượng", "1.5") in rows(report.tables[1])
        assert ("Mã hàng (chưa có giá trị)", "") in rows(report.tables[2])
        assert ("Bản sửa đổi", "2") in rows(report.tables[-1])
    elif format_name == "pptx":
        from test_export_pptx import read_sections

        content = read_sections(response.content)
        assert ("Số lượng", "1.5") in content["item:1"]
        assert ("Mã hàng (chưa có giá trị)", "") in content["item:2"]
        assert ("Bản sửa đổi", "2") in content["metadata"]
    else:
        from io import BytesIO

        with Image.open(BytesIO(response.content)) as image:
            assert image.width == 1600 and image.height <= 10000
        assert accepted[0]["data"]["items"][0]["quantity"] == "1.5"
        assert accepted[0]["data"]["items"][1]["product_code"] is None
        assert accepted[0]["revision"] == 2
    (event,) = receipts(api, path)
    assert event["revision"] == 2 and event["changes"] == {"format": format_name}
    latest = api.get(path).json()
    assert latest["review"]["revision"] == 3
    assert (
        latest["review"]["invoice_edits"]["rows"][0]["cells"]["quantity"]["reviewed_value"] == "2.5"
    )
