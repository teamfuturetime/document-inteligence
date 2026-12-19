"""Barrier-based checks at the actual JSON encoding boundary; no timing sleeps."""

import threading
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager

import pytest
from test_export_snapshot import confirmed, exports
from test_product import INVOICE, revision_request
from test_product import product as product

import docintel.api.documents as routes


@pytest.mark.parametrize("mutation", ["save", "reprocess"])
def test_render_holds_no_connection_or_event_loop_and_keeps_accepted_revision(
    product, monkeypatch, mutation
):
    api, _ = product
    document, path = confirmed(api)
    service = api.app.state.documents
    entered, release = threading.Event(), threading.Event()
    transaction = service.repository.transaction
    active = set()
    params = {"run_id": document["run"]["run_id"], "revision": 1}

    @contextmanager
    def tracked_transaction(*, write=False):
        marker = object()
        with transaction(write=write) as connection:
            active.add(marker)
            try:
                yield connection
            finally:
                active.remove(marker)

    class HeldJSON(routes.JSONResponse):
        def render(self, content):
            assert not active, "Snapshot connection must close before encoding"
            entered.set()
            assert release.wait(10), "Test did not release renderer"
            return super().render(content)

    monkeypatch.setattr(service.repository, "transaction", tracked_transaction)
    monkeypatch.setattr(routes, "JSONResponse", HeldJSON)
    with ThreadPoolExecutor(max_workers=2) as pool:
        exporting = pool.submit(api.get, path + "/export", params=params)
        try:
            assert entered.wait(5), "Export did not reach encoder"
            # These HTTP operations must finish while rendering is still held.
            assert pool.submit(api.get, "/api/v1/health").result(timeout=5).status_code == 200
            assert not exports(service, document["document_id"])
            if mutation == "save":
                changed = pool.submit(
                    api.put,
                    path + "/review",
                    json={
                        **revision_request(document),
                        "expected_status": "confirmed",
                        "fields": {
                            "seller_name": {"is_reviewed": True, "reviewed_value": "Dữ liệu mới"}
                        },
                    },
                ).result(timeout=5)
                assert changed.status_code == 200
                assert (
                    pool.submit(api.post, path + "/confirm", json=revision_request(changed.json()))
                    .result(timeout=5)
                    .status_code
                    == 200
                )
                code = "REVISION_CONFLICT"
            else:
                changed = pool.submit(
                    api.post, path + "/runs", json={"expected_run_id": params["run_id"]}
                ).result(timeout=5)
                assert changed.status_code == 202
                code = "STALE_RUN"
            stale = pool.submit(api.get, path + "/export", params=params).result(timeout=5)
            assert stale.status_code == 409
            assert stale.json()["error"]["code"] == code
        finally:
            release.set()
        response = exporting.result(timeout=5)
    assert response.status_code == 200
    artifact = response.json()
    assert artifact["data"] == INVOICE
    assert artifact["run_id"] == params["run_id"]
    assert artifact["revision"] == 1
    assert response.headers["content-disposition"].endswith('-r1.json"')
    receipts = exports(service, document["document_id"])
    assert len(receipts) == 1
    assert receipts[0].run_id == params["run_id"]
    assert receipts[0].revision == 1
    assert receipts[0].changes == {"format": "json"}
