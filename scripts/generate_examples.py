import json

from docintel import __version__
from docintel.config import ROOT
from docintel.domain.auth import SessionState
from docintel.domain.documents import ProductExportArtifact
from docintel.domain.invoice import HEAD
from docintel.domain.models import ExportArtifact
from docintel.domain.operations import Readiness
from docintel.services.fixtures import FixtureService


def write(name: str, value):
    path = ROOT / "contracts/examples" / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps(value, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
        newline="\n",
    )


fixture = FixtureService(ROOT, enabled=True).view("fixture_001")
write("fixture-view.json", fixture.model_dump(mode="json"))
write("draft-invalid.json", {"student_id": "00123456", "date_of_birth": "2005-02-31"})
export = ExportArtifact(
    document_id=fixture.run.document_id,
    run_id=fixture.run.run_id,
    revision=1,
    data=fixture.draft.model_dump(),
    review_status="confirmed",
    provenance=fixture.run.provenance,
)
write("export-fixture.json", export.model_dump(mode="json"))
write(
    "error-unavailable.json",
    {
        "error": {
            "code": "PROVIDER_UNAVAILABLE",
            "message": "Chế độ mẫu giả lập chưa được bật.",
            "request_id": "fixture-request-id",
        }
    },
)
print("Generated contract examples; confirmed export is illustrative only.")
write("session-local.json", SessionState(mode="local").model_dump(mode="json"))
write("session-anonymous.json", SessionState(mode="session").model_dump(mode="json"))
for status, database, worker, provider in (
    ("ready", "ready", "ready", "ready"),
    ("not_ready", "unavailable", "stopped", "unavailable"),
):
    example = Readiness(
        status=status,
        app_version=__version__,
        lifecycle="running",
        database=database,
        worker=worker,
        provider=provider,
        provider_mode="tesseract",
        auth_mode="local",
    )
    write(
        "readiness-" + status.replace("_", "-") + ".json",
        example.model_dump(mode="json"),
    )

invoice = json.loads(
    (ROOT / "contracts/examples/product-export-synthetic.json").read_text(
        encoding="utf-8"
    )
)
invoice["schema_version"] = "2.0.0"
invoice["data"].update(dict.fromkeys(HEAD))
invoice["data"].update(
    subtotal=1000000,
    items=[
        {
            "line_no": 1,
            "product_code": "001",
            "product_name": "Sản phẩm mẫu",
            "unit": "kg",
            "quantity": "2.5",
            "unit_price": 400000,
            "discount_amount": 0,
            "line_amount": 1000000,
        }
    ],
)
write(
    "invoice-v2.json",
    ProductExportArtifact.model_validate_json(json.dumps(invoice)).model_dump(
        mode="json"
    ),
)
