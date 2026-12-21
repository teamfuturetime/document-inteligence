import hashlib
import json
import logging
import re
import sqlite3
from copy import copy
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
from uuid import uuid4

from document_pipeline.config import PipelineConfig
from document_pipeline.errors import PipelineError
from document_pipeline.preprocessing import prepare_image
from document_pipeline.service import DocumentPipeline
from document_pipeline.tesseract import probe
from pydantic import ValidationError

from docintel.adapters.gemini import GeminiAttemptsFailed, read_invoice
from docintel.adapters.pipeline import to_domain
from docintel.config import Settings
from docintel.domain.documents import (
    DEFINITIONS,
    DetailedInvoice,
    DocumentDetail,
    DocumentHistory,
    DocumentList,
    DocumentSummary,
    FinalInvoiceData,
    HistoryEvent,
    ProductExportArtifact,
    ProductInsights,
    ProductReviewedField,
    ProductRevision,
    ProductRun,
    ReviewRequest,
    RevisionRequest,
    effective_values,
    validate_values,
)
from docintel.domain.invoice import InvoiceDetails, InvoiceEdits, check_totals
from docintel.domain.models import FinalApplicationData, Provenance
from docintel.repositories.sqlite import DocumentRepository, now
from docintel.services.local_ocr import paddle_runtime, verify_paddle_assets
from docintel.services.notifications import DocumentConfirmed
from docintel.storage.local import LocalDocumentStorage

logger = logging.getLogger(__name__)


def upload_persistence_error():
    return ProductError(
        500, "INTERNAL_ERROR", "Không thể lưu tài liệu. Kiểm tra bộ nhớ/quyền ghi rồi thử lại."
    )


class ProductError(Exception):
    def __init__(
        self, status: int, code: str, message: str, *, headers: dict[str, str] | None = None
    ):
        super().__init__(message)
        self.status, self.code, self.message = status, code, message
        self.headers = headers


def require(row):
    if row is None:
        raise ProductError(404, "DOCUMENT_NOT_FOUND", "Không tìm thấy tài liệu hoặc lần xử lý.")
    return row


def event(connection, document_id, run_id, revision, action, changes):
    connection.execute(
        "INSERT INTO events(document_id,run_id,revision,action,occurred_at,changes_json) "
        "VALUES(?,?,?,?,?,?)",
        (document_id, run_id, revision, action, now(), json.dumps(changes)),
    )


def machine_run(row) -> ProductRun:
    content = json.loads(row["result_json"]) if row["result_json"] else {}
    return ProductRun.model_validate_json(
        json.dumps(
            {
                "run_id": row["run_id"],
                "status": row["status"],
                "created_at": row["created_at"],
                "finished_at": row["finished_at"],
                "error_code": row["error_code"],
                **content,
            }
        )
    )


def revision_view(row, run: ProductRun, document_type: str) -> ProductRevision | None:
    if row is None:
        return None
    stored = json.loads(row["fields_json"])
    edits = None
    errors = []
    warnings = []
    if run.invoice is not None:
        edits = InvoiceEdits.model_validate(stored.pop("_invoice"))
    fields = {key: ProductReviewedField.model_validate(value) for key, value in stored.items()}
    data = effective_values(document_type, run.fields, fields)
    if edits:
        try:
            details = InvoiceDetails.model_validate(edits.resolve(run.invoice))
            warnings = check_totals(details, data.get("total_amount"))
        except ValidationError as exc:
            for err in exc.errors(include_input=False):
                loc = err["loc"]
                path = f"Dòng {loc[1] + 1} · {loc[2]}" if loc[0] == "items" else loc[0]
                errors.append(f"{path} sai định dạng.")
    return ProductRevision(
        invoice_edits=edits,
        invoice_errors=errors,
        invoice_warnings=warnings,
        revision=row["revision"],
        review_status=row["review_status"],
        fields=fields,
        effective_data=data,
        validation_issues=validate_values(document_type, data),
        saved_at=datetime.fromisoformat(row["saved_at"]),
    )


def summary(row) -> DocumentSummary:
    return DocumentSummary.model_validate_json(
        json.dumps({key: row[key] for key in DocumentSummary.model_fields})
    )


SUMMARY_SELECT = """
SELECT d.*,r.status,(SELECT review_status FROM revisions v WHERE v.run_id=d.latest_run_id
ORDER BY revision DESC LIMIT 1) review_status
FROM documents d JOIN runs r ON r.run_id=d.latest_run_id
"""


@dataclass(frozen=True)
class ConfirmationResult:
    detail: DocumentDetail
    notice: DocumentConfirmed | None


class DocumentService:
    def __init__(self, settings: Settings):
        self.owner_id = "local"
        self.settings = settings
        self.repository = DocumentRepository(settings.runtime_dir / "documents.sqlite3")
        self.repository.initialize()
        self.storage = LocalDocumentStorage(settings.runtime_dir / "documents")
        self.pipeline_config = PipelineConfig(
            max_upload_bytes=settings.max_upload_bytes,
            max_image_pixels=settings.max_image_pixels,
            timeout_seconds=float(settings.provider_timeout_seconds),
        )
        self.pipeline = DocumentPipeline(
            settings.tessdata_dir,
            settings.tesseract_executable,
            self.pipeline_config,
            paddle_runtime=paddle_runtime() if settings.provider_mode == "paddleocr" else None,
        )

    def for_owner(self, owner_id: str) -> DocumentService:
        if owner_id != "local" and not re.fullmatch(r"[0-9a-f]{32}", owner_id):
            raise ValueError("Invalid server principal")
        scoped = copy(self)
        scoped.owner_id = owner_id
        return scoped

    def ensure_ready(self):
        if self.settings.provider_mode == "paddleocr":
            try:
                return verify_paddle_assets(paddle_runtime())
            except PipelineError as exc:
                raise ProductError(503, exc.code, str(exc)) from exc
        if self.settings.provider_mode != "tesseract":
            raise ProductError(
                503, "PROVIDER_UNAVAILABLE", "Cần bật provider tesseract cho OCR thật."
            )
        try:
            return probe(self.settings.tesseract_executable, self.settings.tessdata_dir)
        except PipelineError as exc:
            raise ProductError(503, exc.code, str(exc)) from exc

    def list_documents(
        self, limit: int, offset: int, document_type: str | None = None, status: str | None = None
    ) -> DocumentList:
        conditions, params = ["d.owner_id=?"], [self.owner_id]
        if document_type:
            conditions.append("d.document_type=?")
            params.append(document_type)
        if status:
            conditions.append("r.status=?")
            params.append(status)
        where = " WHERE " + " AND ".join(conditions) if conditions else ""
        with self.repository.transaction() as connection:
            total = connection.execute(
                "SELECT count(*) FROM (" + SUMMARY_SELECT + where + ")", params
            ).fetchone()[0]
            rows = connection.execute(
                SUMMARY_SELECT
                + where
                + " ORDER BY d.created_at DESC,d.document_id DESC LIMIT ? OFFSET ?",
                [*params, limit, offset],
            ).fetchall()
        return DocumentList(
            items=[summary(row) for row in rows], total=total, limit=limit, offset=offset
        )

    def detail(self, document_id: str, run_id: str | None = None) -> DocumentDetail:
        with self.repository.transaction() as connection:
            document = require(
                connection.execute(
                    SUMMARY_SELECT + " WHERE d.document_id=? AND d.owner_id=?",
                    (document_id, self.owner_id),
                ).fetchone()
            )
            selected = run_id or document["latest_run_id"]
            run = machine_run(
                require(
                    connection.execute(
                        "SELECT * FROM runs WHERE document_id=? AND run_id=?",
                        (document_id, selected),
                    ).fetchone()
                )
            )
            revision = connection.execute(
                "SELECT * FROM revisions WHERE run_id=? ORDER BY revision DESC LIMIT 1", (selected,)
            ).fetchone()
        return DocumentDetail(
            **summary(document).model_dump(),
            image_url=f"/api/v1/documents/{document_id}/image",
            definitions=DEFINITIONS[document["document_type"]],
            run=run,
            review=revision_view(revision, run, document["document_type"]),
            is_latest_run=selected == document["latest_run_id"],
        )

    def route(self, document_type, provider, send_to_google, model: str | None = None):
        if provider == "local" and not send_to_google:
            if model is not None:
                raise ProductError(
                    422, "GEMINI_INVALID_MODEL", "Chỉ chọn model khi xử lý bằng Google."
                )
            self.ensure_ready()
            if self.settings.provider_mode == "paddleocr":
                if document_type != "hoa_don":
                    raise ProductError(
                        422, "UNSUPPORTED_SCHEMA", "PaddleOCR chỉ thử nghiệm trên hóa đơn."
                    )
                return json.dumps({"metadata": {"local_engine": "paddleocr"}})
            return None
        if provider != "gemini" or document_type != "hoa_don" or not send_to_google:
            raise ProductError(422, "GEMINI_CONSENT", "Cần đồng ý gửi hóa đơn tới Google.")
        if self.settings.gemini_error:
            raise ProductError(503, self.settings.gemini_error, "Kiểm tra cấu hình .env.gemini.")
        explicit = model is not None
        selected_model = model if explicit else self.settings.gemini_model
        if selected_model not in self.settings.gemini_models:
            raise ProductError(
                422,
                "GEMINI_INVALID_MODEL",
                "Model đã chọn không nằm trong danh sách cho phép.",
            )
        fallback = "" if explicit else self.settings.gemini_fallback_model
        return json.dumps(
            {
                "metadata": {
                    "provider": "gemini",
                    "model": selected_model,
                    "fallback": fallback,
                    "model_selection": "explicit" if explicit else "default",
                }
            }
        )

    def upload(
        self,
        data: bytes,
        document_type: str,
        data_origin: str,
        filename: str,
        idempotency_key: str | None,
        provider: str = "local",
        send_to_google: bool = False,
        model: str | None = None,
    ) -> DocumentDetail:
        if (provider == "gemini") != send_to_google:
            raise ProductError(422, "GEMINI_CONSENT", "Cần đồng ý gửi hóa đơn tới Google.")
        if provider == "local" and model is not None:
            raise ProductError(422, "GEMINI_INVALID_MODEL", "Chỉ chọn model khi xử lý bằng Google.")
        digest = hashlib.sha256(data).hexdigest()

        def find_previous(connection):
            if not idempotency_key:
                return None
            previous = connection.execute(
                "SELECT * FROM documents WHERE idempotency_key=? AND owner_id=?",
                (idempotency_key, self.owner_id),
            ).fetchone()
            if previous is None:
                return None
            # Check the original upload even after the owner has reprocessed the file.
            initial = connection.execute(
                "SELECT result_json FROM runs WHERE document_id=? ORDER BY rowid LIMIT 1",
                (previous["document_id"],),
            ).fetchone()
            meta = json.loads(initial["result_json"] or "{}").get("metadata", {})
            original = "gemini" if meta.get("provider") == "gemini" else "local"
            original_model = (
                meta.get("model")
                if original == "gemini" and meta.get("model_selection") == "explicit"
                else None
            )
            if (
                previous["input_sha256"],
                previous["document_type"],
                previous["data_origin"],
                original,
                original_model,
            ) != (
                digest,
                document_type,
                data_origin,
                provider,
                model if provider == "gemini" else None,
            ):
                raise ProductError(409, "IDEMPOTENCY_CONFLICT", "Khóa đã dùng cho yêu cầu khác.")
            return previous

        with self.repository.transaction() as connection:
            existing = find_previous(connection)
        if existing:
            return self.detail(existing["document_id"])
        route = self.route(document_type, provider, send_to_google, model)
        try:
            page = prepare_image(
                data,
                self.pipeline_config.model_copy(
                    update={
                        "timeout_seconds": min(5.0, self.pipeline_config.timeout_seconds),
                    }
                ),
            )
        except PipelineError as exc:
            if exc.code in ("FILE_TOO_LARGE", "IMAGE_TOO_LARGE"):
                status = 413
            elif exc.code == "PROCESSING_TIMEOUT" and data.startswith(b"%PDF-"):
                status = 408
            else:
                status = 415
            raise ProductError(status, exc.code, str(exc)) from exc
        document_id, run_id, created = uuid4().hex, uuid4().hex, now()
        database_started = False
        try:
            self.storage.write(document_id, "source", data)
            self.storage.write(document_id, "preview", page.png)
            database_started = True
            with self.repository.transaction(write=True) as connection:
                # Serialize the retry decision with admission, before capacity rejection.
                replay = find_previous(connection)
                if replay:
                    self.discard_failed_upload(document_id)
                    return self.detail(replay["document_id"])
                self.check_capacity(connection)
                connection.execute(
                    "INSERT INTO documents(document_id,document_type,filename,data_origin,"
                    "input_sha256,image_width,image_height,created_at,"
                    "latest_run_id,idempotency_key,owner_id) "
                    "VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                    (
                        document_id,
                        document_type,
                        filename,
                        data_origin,
                        digest,
                        page.width,
                        page.height,
                        created,
                        run_id,
                        idempotency_key,
                        self.owner_id,
                    ),
                )
                connection.execute(
                    "INSERT INTO runs(run_id,document_id,status,created_at,result_json) "
                    "VALUES(?,?,'queued',?,?)",
                    (run_id, document_id, created, route),
                )
                event(connection, document_id, run_id, None, "uploaded", {"input_sha256": digest})
        except BaseException as exc:
            self.discard_failed_upload(document_id, check_persisted=database_started)
            if isinstance(exc, (OSError, sqlite3.Error)):
                raise upload_persistence_error() from exc
            raise
        return self.detail(document_id)

    def discard_failed_upload(self, document_id: str, *, check_persisted=False):
        if check_persisted:
            # Commit may have succeeded before its acknowledgement failed. Never remove
            # assets referenced by a committed row, or when rollback cannot be verified.
            try:
                with self.repository.transaction() as connection:
                    persisted = connection.execute(
                        "SELECT 1 FROM documents WHERE document_id=?", (document_id,)
                    ).fetchone()
                if persisted:
                    return
            except Exception:
                logger.warning("Upload assets retained: persistence outcome could not be verified")
                return
        try:
            self.storage.discard(document_id)
        except Exception:
            # Fixed message only: exception strings can contain paths or SQL. Preserve
            # the original failure, and leave orphan assets for explicit offline inspection.
            logger.warning("Upload cleanup failed: orphan assets require offline inspection")

    def check_capacity(self, connection):
        pending = connection.execute(
            "SELECT count(*) FROM runs WHERE status IN ('queued','running')"
        ).fetchone()[0]
        if pending >= self.settings.max_pending_runs:
            raise ProductError(429, "QUEUE_FULL", "Hàng đợi đã đầy. Vui lòng thử lại sau.")

    def reprocess(
        self,
        document_id: str,
        expected_run_id: str,
        provider: str = "local",
        send_to_google: bool = False,
        model: str | None = None,
    ) -> DocumentDetail:
        detail = self.detail(document_id)
        route = self.route(detail.document_type, provider, send_to_google, model)
        with self.repository.transaction(write=True) as connection:
            document = require(
                connection.execute(
                    "SELECT * FROM documents WHERE document_id=? AND owner_id=?",
                    (document_id, self.owner_id),
                ).fetchone()
            )
            run = require(
                connection.execute(
                    "SELECT * FROM runs WHERE run_id=?", (document["latest_run_id"],)
                ).fetchone()
            )
            if expected_run_id != run["run_id"] or run["status"] in ("queued", "running"):
                raise ProductError(409, "RUN_CONFLICT", "Lần xử lý đã đổi hoặc còn đang chạy.")
            self.check_capacity(connection)
            run_id = uuid4().hex
            connection.execute(
                "INSERT INTO runs(run_id,document_id,status,created_at,result_json) "
                "VALUES(?,?,'queued',?,?)",
                (run_id, document_id, now(), route),
            )
            connection.execute(
                "UPDATE documents SET latest_run_id=? WHERE document_id=?", (run_id, document_id)
            )
            changes = {"previous_run_id": expected_run_id, "provider": provider}
            if provider == "gemini":
                changes["model"] = model or self.settings.gemini_model
                changes["model_selection"] = "explicit" if model is not None else "default"
            event(
                connection,
                document_id,
                run_id,
                None,
                "reprocess_requested",
                changes,
            )
        return self.detail(document_id)

    def checked_revision(self, connection, document_id: str, request: RevisionRequest):
        document = require(
            connection.execute(
                "SELECT * FROM documents WHERE document_id=? AND owner_id=?",
                (document_id, self.owner_id),
            ).fetchone()
        )
        if document["latest_run_id"] != request.run_id:
            raise ProductError(409, "STALE_RUN", "Đang xem lần xử lý cũ; hãy tải bản mới.")
        run = machine_run(
            require(
                connection.execute(
                    "SELECT * FROM runs WHERE run_id=?", (request.run_id,)
                ).fetchone()
            )
        )
        revision = connection.execute(
            "SELECT * FROM revisions WHERE run_id=? ORDER BY revision DESC LIMIT 1",
            (request.run_id,),
        ).fetchone()
        if run.status != "succeeded" or not revision:
            raise ProductError(409, "RUN_NOT_READY", "Lần xử lý chưa có kết quả để review.")
        if revision["revision"] != request.expected_revision:
            raise ProductError(
                409, "REVISION_CONFLICT", "Bản đã thay đổi. Hãy đối chiếu trước khi lưu."
            )
        return document, run, revision

    def save_review(self, document_id: str, request: ReviewRequest) -> DocumentDetail:
        with self.repository.transaction(write=True) as connection:
            document, run, row = self.checked_revision(
                connection,
                document_id,
                RevisionRequest(
                    run_id=request.run_id,
                    expected_revision=request.expected_revision,
                ),
            )
            allowed = {field.field_id for field in DEFINITIONS[document["document_type"]]}
            if row["review_status"] != (request.expected_status or "draft"):
                raise ProductError(
                    409,
                    "REVIEW_STATE_CONFLICT",
                    "Trạng thái đã thay đổi; hãy đối chiếu trước khi lưu.",
                )
            if set(request.fields) - allowed:
                raise ProductError(422, "INVALID_FIELD", "Trường không thuộc schema tài liệu.")
            previous = json.loads(row["fields_json"])
            fields = {
                **previous,
                **{key: field.model_dump() for key, field in request.fields.items()},
            }
            if request.invoice_edits is not None:
                if not run.invoice:
                    raise ProductError(422, "INVALID_FIELD", "Lần xử lý không có bảng hàng.")
                fields["_invoice"] = request.invoice_edits.model_dump()
            number = row["revision"] + 1
            connection.execute(
                "INSERT INTO revisions VALUES(?,?,'draft',?,?)",
                (run.run_id, number, json.dumps(fields), now()),
            )
            event(
                connection,
                document_id,
                run.run_id,
                number,
                "review_saved",
                {
                    key: {"old": previous[key], "new": value}
                    for key, value in fields.items()
                    if previous[key] != value
                },
            )
        return self.detail(document_id)

    def confirm(self, document_id: str, request: RevisionRequest) -> DocumentDetail:
        # Keep the synchronous business service API; delivery belongs to the HTTP adapter.
        return self.confirm_with_notice(document_id, request).detail

    def confirm_with_notice(self, document_id: str, request: RevisionRequest) -> ConfirmationResult:
        notice = None
        with self.repository.transaction(write=True) as connection:
            document, run, row = self.checked_revision(connection, document_id, request)
            review = revision_view(row, run, document["document_type"])
            if review.validation_issues or review.invoice_errors:
                raise ProductError(
                    422, "VALIDATION_FAILED", "Cần sửa các trường lỗi trước xác nhận."
                )
            self.final_data(document["document_type"], review, run)
            if row["review_status"] != "confirmed":
                connection.execute(
                    "UPDATE revisions SET review_status='confirmed' WHERE run_id=? AND revision=?",
                    (run.run_id, request.expected_revision),
                )
                event(
                    connection, document_id, run.run_id, request.expected_revision, "confirmed", {}
                )
                notice = DocumentConfirmed(document_id, run.run_id, request.expected_revision)
        # Returning a receipt is only possible after the transaction context committed.
        return ConfirmationResult(self.detail(document_id), notice)

    @staticmethod
    def final_data(document_type: str, review: ProductRevision, run: ProductRun):
        values = review.effective_data
        if run.invoice:
            return DetailedInvoice.model_validate(
                {**values, **review.invoice_edits.resolve(run.invoice)}
            )
        model = FinalInvoiceData if document_type == "hoa_don" else FinalApplicationData
        return model.model_validate(values)

    def export_snapshot(self, document_id: str, request: RevisionRequest) -> ProductExportArtifact:
        """Capture one checked persisted revision without recording a successful export."""
        with self.repository.transaction() as connection:
            document, run, row = self.checked_revision(connection, document_id, request)
            review = revision_view(row, run, document["document_type"])
            if review.review_status != "confirmed":
                raise ProductError(409, "NOT_CONFIRMED", "Cần xác nhận bản đã lưu trước khi xuất.")
            if review.validation_issues or review.invoice_errors:
                raise ProductError(422, "VALIDATION_FAILED", "Bản lưu không đạt validation.")
            return ProductExportArtifact(
                schema_version="2.0.0" if run.invoice else "1.0.0",
                document_type=document["document_type"],
                document_id=document_id,
                run_id=run.run_id,
                revision=review.revision,
                data=self.final_data(document["document_type"], review, run),
                provenance=Provenance(
                    data_origin=document["data_origin"], prediction_source="model"
                ),
                exported_at=datetime.fromisoformat(now()),
            )

    def record_export(self, artifact: ProductExportArtifact, format: str) -> None:
        """Record fully encoded output, not client delivery, against the accepted snapshot.

        Call only after rendering succeeds. Do not recheck latest run/revision here:
        edits after snapshot acceptance must not relabel or invalidate that output.
        """
        with self.repository.transaction(write=True) as connection:
            require(
                connection.execute(
                    "SELECT 1 FROM documents WHERE document_id=? AND owner_id=?",
                    (artifact.document_id, self.owner_id),
                ).fetchone()
            )
            event(
                connection,
                artifact.document_id,
                artifact.run_id,
                artifact.revision,
                "exported",
                {"format": format},
            )

    def history(self, document_id: str) -> DocumentHistory:
        with self.repository.transaction() as connection:
            require(
                connection.execute(
                    "SELECT 1 FROM documents WHERE document_id=? AND owner_id=?",
                    (document_id, self.owner_id),
                ).fetchone()
            )
            runs = connection.execute(
                "SELECT * FROM runs WHERE document_id=? ORDER BY created_at DESC,run_id DESC",
                (document_id,),
            ).fetchall()
            rows = connection.execute(
                "SELECT * FROM events WHERE document_id=? ORDER BY event_id DESC", (document_id,)
            ).fetchall()
        return DocumentHistory(
            runs=[machine_run(row) for row in runs],
            events=[
                HistoryEvent(
                    run_id=row["run_id"],
                    revision=row["revision"],
                    action=row["action"],
                    occurred_at=datetime.fromisoformat(row["occurred_at"]),
                    changes=json.loads(row["changes_json"]),
                )
                for row in rows
            ],
        )

    def insights(self) -> ProductInsights:
        reviewed = corrected = 0
        with self.repository.transaction() as connection:
            count = connection.execute(
                "SELECT count(*) FROM documents WHERE owner_id=?", (self.owner_id,)
            ).fetchone()[0]
            completed = connection.execute(
                "SELECT count(*) FROM runs r JOIN documents d USING(document_id) "
                "WHERE r.status='succeeded' AND d.owner_id=?",
                (self.owner_id,),
            ).fetchone()[0]
            failed = connection.execute(
                "SELECT count(*) FROM runs r JOIN documents d USING(document_id) "
                "WHERE r.status IN ('failed','unavailable') AND d.owner_id=?",
                (self.owner_id,),
            ).fetchone()[0]
        documents = self.list_documents(100, 0)
        # Aggregate all documents in bounded pages, not only the first screen.
        confirmed = 0
        for offset in range(0, documents.total, 100):
            for item in self.list_documents(100, offset).items:
                detail = self.detail(item.document_id)
                if detail.review:
                    confirmed += detail.review.review_status == "confirmed"
                    machine = {
                        field.field_id: field.normalized_value for field in detail.run.fields
                    }
                    for key, value in detail.review.fields.items():
                        if value.is_reviewed:
                            reviewed += 1
                            corrected += detail.review.effective_data[key] != machine.get(key)
        return ProductInsights(
            documents=count,
            completed_runs=completed,
            failed_runs=failed,
            confirmed_documents=confirmed,
            reviewed_fields=reviewed,
            corrected_fields=corrected,
        )

    def recover_interrupted(self):
        if self.owner_id != "local":
            raise RuntimeError("Only the internal worker service can recover shared jobs")
        with self.repository.transaction(write=True) as connection:
            interrupted = connection.execute("SELECT * FROM runs WHERE status='running'").fetchall()
            for row in interrupted:
                connection.execute(
                    "UPDATE runs SET status='failed',error_code='PROCESSING_INTERRUPTED',"
                    "finished_at=? WHERE run_id=?",
                    (now(), row["run_id"]),
                )
                event(connection, row["document_id"], row["run_id"], None, "interrupted", {})

    def process_next(self) -> bool:
        if self.owner_id != "local":
            raise RuntimeError("Only the internal worker service can process shared jobs")
        with self.repository.transaction(write=True) as connection:
            row = connection.execute(
                "SELECT r.*,d.document_type,d.input_sha256 FROM runs r "
                "JOIN documents d USING(document_id) "
                "WHERE r.status='queued' ORDER BY r.created_at,r.run_id LIMIT 1"
            ).fetchone()
            if row is None:
                return False
            connection.execute("UPDATE runs SET status='running' WHERE run_id=?", (row["run_id"],))
        route = {}
        try:
            with self.storage.path(row["document_id"], "source").open("rb") as stream:
                data = stream.read(self.settings.max_upload_bytes + 1)
            if hashlib.sha256(data).hexdigest() != row["input_sha256"]:
                raise PipelineError("INPUT_CHANGED", "Dữ liệu nguồn không khớp checksum đã lưu.")
            route = machine_run(row).metadata
            if route.get("provider") == "gemini":
                selection = route.get("model_selection", "default")
                selected_model = route.get("model")
                if (
                    self.settings.gemini_error
                    or not selected_model
                    or selected_model not in self.settings.gemini_models
                    or selection not in ("default", "explicit")
                ):
                    raise PipelineError("GEMINI_CONFIG_CHANGED", "Cấu hình Gemini đã thay đổi.")
                if selection == "explicit":
                    if route.get("fallback", "") != "":
                        raise PipelineError("GEMINI_CONFIG_CHANGED", "Cấu hình Gemini đã thay đổi.")
                    run_settings = self.settings.model_copy(
                        update={
                            "gemini_model": selected_model,
                            "gemini_fallback_model": "",
                            "gemini_timeout_seconds": (
                                self.settings.gemini_fallback_timeout_seconds
                                if selected_model == "gemma-4-31b-it"
                                else self.settings.gemini_timeout_seconds
                            ),
                        }
                    )
                else:
                    if (
                        selected_model != self.settings.gemini_model
                        or route.get("fallback", "") != self.settings.gemini_fallback_model
                    ):
                        raise PipelineError("GEMINI_CONFIG_CHANGED", "Cấu hình Gemini đã thay đổi.")
                    run_settings = self.settings
                page = prepare_image(data, self.pipeline_config)
                result = read_invoice(run_settings, page.png)
                result["metadata"]["model_selection"] = selection
            else:
                requested = route.get("local_engine", "tesseract")
                if requested != self.settings.provider_mode:
                    raise PipelineError("LOCAL_ENGINE_CHANGED", "Cấu hình OCR Local đã thay đổi.")
                result = to_domain(self.pipeline.run(data, row["document_type"]))
            with self.repository.transaction(write=True) as connection:
                connection.execute(
                    "UPDATE runs SET status='succeeded',finished_at=?,result_json=? WHERE run_id=?",
                    (now(), json.dumps(result), row["run_id"]),
                )
                fields = {
                    definition.field_id: {"is_reviewed": False, "reviewed_value": None}
                    for definition in DEFINITIONS[row["document_type"]]
                }
                if "invoice" in result:
                    from docintel.domain.invoice import InvoiceMachine

                    machine = InvoiceMachine.model_validate(result["invoice"])
                    fields["_invoice"] = InvoiceEdits.initial(machine).model_dump()
                connection.execute(
                    "INSERT INTO revisions VALUES(?,1,'draft',?,?)",
                    (row["run_id"], json.dumps(fields), now()),
                )
                event(connection, row["document_id"], row["run_id"], 1, "processed", {})
        except Exception as exc:
            code = exc.code if isinstance(exc, PipelineError) else "PROCESSING_FAILED"
            status = (
                "unavailable"
                if code in ("PROVIDER_UNAVAILABLE", "MODEL_HASH_MISMATCH")
                else "failed"
            )
            failure = row["result_json"]
            if isinstance(exc, GeminiAttemptsFailed):
                failure = json.dumps(
                    {
                        "metadata": {
                            **exc.metadata,
                            "model_selection": route.get("model_selection", "default"),
                        }
                    }
                )
            with self.repository.transaction(write=True) as connection:
                connection.execute(
                    "UPDATE runs SET status=?,finished_at=?,error_code=?,result_json=? "
                    "WHERE run_id=?",
                    (status, now(), code, failure, row["run_id"]),
                )
                event(
                    connection,
                    row["document_id"],
                    row["run_id"],
                    None,
                    "processing_failed",
                    {"error_code": code},
                )
        return True

    def image_path(self, document_id: str) -> Path:
        self.detail(document_id)
        path = self.storage.path(document_id, "preview")
        if not path.is_file():
            raise ProductError(404, "IMAGE_UNAVAILABLE", "Không tìm thấy ảnh nguồn.")
        return path
