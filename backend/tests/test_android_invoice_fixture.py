import json
from pathlib import Path

import pytest
from android_invoice_server import INVOICE_ID, INVOICE_RUN, invoice_app
from android_library_server import CONFIRMED_ID
from fastapi.testclient import TestClient
from pydantic import ValidationError
from test_android_library_fixture import login

from docintel.domain.documents import DocumentDetail


def test_invoice_fixture_counts_real_exports_for_both_schema_versions(tmp_path):
    with TestClient(invoice_app(tmp_path / "runtime")) as api:
        login(api, "alpha")
        for index, document in enumerate((CONFIRMED_ID, INVOICE_ID), 1):
            path = f"/api/v1/documents/{document}"
            detail = api.get(path).json()
            DocumentDetail.model_validate_json(json.dumps(detail))
            assert detail["review"]["review_status"] == "confirmed"
            assert detail["review"]["validation_issues"] == []
            before = api.get("/__invoice219/stats").json()
            assert before["export_events"] == index - 1
            result = api.get(
                path + "/export",
                params={
                    "run_id": detail["run"]["run_id"],
                    "revision": detail["review"]["revision"],
                },
            )
            assert result.status_code == 200
            assert result.json()["schema_version"] == ("1.0.0" if index == 1 else "2.0.0")
            after = api.get("/__invoice219/stats").json()
            assert after["export_gets"] == after["export_events"] == index
            assert after["detail_gets"] == index
            assert after["ocr_executed"] is False
        login(api, "beta")
        assert api.get(f"/api/v1/documents/{INVOICE_ID}").status_code == 404
        assert (
            api.get(
                f"/api/v1/documents/{INVOICE_ID}/export",
                params={"run_id": INVOICE_RUN, "revision": 1},
            ).status_code
            == 404
        )
        assert api.get("/__invoice219/stats").json()["export_events"] == 2


@pytest.mark.parametrize("edited", [False, True])
@pytest.mark.parametrize(
    "value,accepted",
    [
        ("A" * 2048, True),
        ("\U00020000" * 1500, True),
        ("\U00020000" * 2048, True),
        ("A" * 1024 + "\U00020000" * 1024, True),
        ("A" * 2049, False),
        ("\U00020000" * 2049, False),
    ],
    ids=["bmp2048", "supp1500", "supp2048", "mixed2048", "bmp2049", "supp2049"],
)
def test_android_unicode_cases_match_canonical_document_detail(value, accepted, edited):
    root = Path(__file__).resolve().parents[2]
    detail = json.loads(
        (root / "android/app/src/androidTest/assets/invoice219-detail.json").read_text()
    )
    if edited:
        detail["review"]["invoice_edits"]["header"]["buyer_name"] = {
            "is_reviewed": True,
            "reviewed_value": value,
        }
    else:
        detail["run"]["invoice"]["header"]["buyer_name"] = {
            "raw_value": value,
            "normalized_value": value,
            "observation": "found",
        }
    if accepted:
        canonical = DocumentDetail.model_validate_json(json.dumps(detail))
        assert DocumentDetail.model_validate_json(canonical.model_dump_json()) == canonical
    else:
        with pytest.raises(ValidationError):
            DocumentDetail.model_validate_json(json.dumps(detail))
