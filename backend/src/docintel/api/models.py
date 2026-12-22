from typing import Literal

from pydantic import Field

from docintel.domain.models import Contract, FieldId


class Health(Contract):
    status: Literal["ok"] = "ok"
    app_version: str


class Capabilities(Contract):
    gemini_model: str | None = None
    gemini_models: list[str] = Field(default_factory=list)
    gemini_fallback_model: str | None = None
    gemini_error: str | None = None
    provider_mode: Literal["unconfigured", "fixture", "tesseract", "paddleocr"]
    ocr_ready: bool = False
    max_upload_bytes: int = 5_242_880
    upload_media_types: list[Literal["image/png", "image/jpeg", "application/pdf"]]
    model_benchmark_status: Literal["not_measured"] = "not_measured"
    supported_schemas: list[str]
    features: dict[str, Literal["implemented", "fixture", "planned", "unavailable"]]


class SchemaInfo(Contract):
    document_type: str
    schema_version: str
    status: Literal["provisional"] = "provisional"
    required_fields: list[FieldId]


class FixtureCatalog(Contract):
    prediction_source: Literal["fixture"] = "fixture"
    sample_ids: list[str]


class APIError(Contract):
    code: str
    message: str
    request_id: str


class ErrorEnvelope(Contract):
    error: APIError
