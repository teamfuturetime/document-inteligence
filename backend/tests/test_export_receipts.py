"""Export receipt failure boundaries, including ambiguous commit acknowledgements."""

import sqlite3
from contextlib import contextmanager

import pytest
from fastapi.testclient import TestClient
from test_export_snapshot import confirmed, exports
from test_product import product as product

import docintel.api.documents as routes
import docintel.services.documents as documents
from docintel.domain.documents import ProductExportArtifact


@pytest.mark.parametrize("failure", ["serialize", "encode", "insert", "commit", "lost_ack"])
def test_export_failure_never_returns_attachment_and_preserves_source(
    product, monkeypatch, failure
):
    api, _ = product
    document, path = confirmed(api)
    service = api.app.state.documents
    document_id, run_id = document["document_id"], document["run"]["run_id"]
    params = {"run_id": run_id, "revision": 1}
    before = service.detail(document_id)
    source = service.storage.path(document_id, "source").read_bytes()
    transaction = service.repository.transaction

    with monkeypatch.context() as faults:
        if failure == "serialize":

            def fail_dump(self, *args, **kwargs):
                raise RuntimeError("private serialization detail")

            faults.setattr(ProductExportArtifact, "model_dump", fail_dump)
        elif failure == "encode":

            class BrokenJSON(routes.JSONResponse):
                def render(self, content):
                    raise RuntimeError("private encoder detail")

            faults.setattr(routes, "JSONResponse", BrokenJSON)
        elif failure == "insert":
            original_event = documents.event

            def fail_insert(connection, document_id, run_id, revision, action, changes):
                if action == "exported":
                    raise sqlite3.OperationalError("private insert detail")
                return original_event(connection, document_id, run_id, revision, action, changes)

            faults.setattr(documents, "event", fail_insert)
        else:

            @contextmanager
            def fail_commit(*, write=False):
                with transaction(write=write) as connection:
                    yield connection
                    if write and failure == "commit":
                        raise sqlite3.OperationalError("private rollback detail")
                if write and failure == "lost_ack":
                    raise sqlite3.OperationalError("private acknowledgement detail")

            faults.setattr(service.repository, "transaction", fail_commit)

        # Exercise the real exception handler instead of TestClient re-raising the fault.
        client = TestClient(api.app, raise_server_exceptions=False)
        try:
            response = client.get(path + "/export", params=params)
        finally:
            client.close()
        assert response.status_code == 500
        assert response.headers["content-type"] == "application/json"
        assert "content-disposition" not in response.headers
        error = response.json()["error"]
        assert error["code"] == "INTERNAL_ERROR"
        assert error["request_id"] == response.headers["x-request-id"]
        assert "private" not in response.text

    receipts = exports(service, document_id)
    # Lost ACK is not a rollback. Retain committed history without inventing delivery.
    assert len(receipts) == (1 if failure == "lost_ack" else 0)
    if receipts:
        assert receipts[0].run_id == run_id
        assert receipts[0].revision == 1
        assert receipts[0].changes == {"format": "json"}
    assert service.detail(document_id) == before
    assert service.storage.path(document_id, "source").read_bytes() == source
    assert api.get(path + "/export", params=params).status_code == 200
    assert len(exports(service, document_id)) == len(receipts) + 1


def test_success_is_recorded_after_full_encoding_and_each_retry_is_a_new_receipt(
    product, monkeypatch
):
    api, _ = product
    document, path = confirmed(api)
    service = api.app.state.documents
    encoded = []
    original_event = documents.event

    class ObservedJSON(routes.JSONResponse):
        def render(self, content):
            assert not exports(service, document["document_id"])
            body = super().render(content)
            encoded.append(body)
            return body

    def observe_event(connection, document_id, run_id, revision, action, changes):
        if action == "exported":
            assert encoded and encoded[0].endswith(b"}")
            assert changes == {"format": "json"}
        return original_event(connection, document_id, run_id, revision, action, changes)

    with monkeypatch.context() as observers:
        observers.setattr(routes, "JSONResponse", ObservedJSON)
        observers.setattr(documents, "event", observe_event)
        response = api.get(
            path + "/export", params={"run_id": document["run"]["run_id"], "revision": 1}
        )
    assert response.status_code == 200
    assert response.content == encoded[0]
    receipt = exports(service, document["document_id"])[0]
    assert receipt.changes == {"format": "json"}
    assert receipt.run_id == response.json()["run_id"]
    assert receipt.revision == response.json()["revision"]
    assert (
        receipt.occurred_at
        >= ProductExportArtifact.model_validate_json(response.content).exported_at
    )
    assert (
        api.get(
            path + "/export", params={"run_id": document["run"]["run_id"], "revision": 1}
        ).status_code
        == 200
    )
    assert len(exports(service, document["document_id"])) == 2
