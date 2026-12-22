import asyncio
import re
from typing import Annotated, Literal

from anyio import WouldBlock
from fastapi import APIRouter, Depends, Header, Query, Request
from fastapi.responses import FileResponse, JSONResponse, Response
from starlette.concurrency import run_in_threadpool

from docintel.api.identity import require_identity
from docintel.api.models import ErrorEnvelope
from docintel.api.uploads import receive_upload, upload_error
from docintel.domain.documents import (
    DEFINITIONS,
    DocumentDetail,
    DocumentHistory,
    DocumentList,
    DocumentType,
    ProductExportArtifact,
    ProductInsights,
    ProductSchema,
    ReprocessRequest,
    ReviewRequest,
    RevisionRequest,
)
from docintel.exporting.docx import DOCX_MEDIA_TYPE, render_docx
from docintel.exporting.png import PNG_MEDIA_TYPE, render_png
from docintel.exporting.png_layout import PngLimitError
from docintel.exporting.pptx import PPTX_MEDIA_TYPE, render_pptx
from docintel.exporting.xlsx import XLSX_MEDIA_TYPE, XlsxCellLimitError, render_xlsx
from docintel.services.documents import DocumentService, ProductError
from docintel.services.notifications import notify_safely

router = APIRouter(prefix="/api/v1", tags=["product"], dependencies=[Depends(require_identity)])
XLSX_OVERFLOW_CODE = "EXPORT_TOO_LARGE"
XLSX_OVERFLOW_MESSAGE = "Nội dung vượt giới hạn ô Excel. Hãy tải bản JSON để giữ đầy đủ dữ liệu."
PNG_OVERFLOW_MESSAGE = "Nội dung quá dài để xuất PNG. Hãy chọn Word hoặc Excel."


def service(request: Request) -> DocumentService:
    owner = getattr(request.state, "owner_id", None) or require_identity(request)
    return request.app.state.documents.for_owner(owner)


@router.get("/document-schemas", response_model=list[ProductSchema])
def document_schemas():
    return [
        ProductSchema(document_type=kind, fields=fields) for kind, fields in DEFINITIONS.items()
    ]


@router.get("/documents", response_model=DocumentList)
def documents(
    request: Request,
    limit: Annotated[int, Query(ge=1, le=100)] = 20,
    offset: Annotated[int, Query(ge=0)] = 0,
    document_type: DocumentType | None = None,
    status: Literal["queued", "running", "succeeded", "failed", "unavailable"] | None = None,
):
    return service(request).list_documents(limit, offset, document_type, status)


@router.post(
    "/documents",
    response_model=DocumentDetail,
    status_code=202,
    responses={
        400: {"model": ErrorEnvelope},
        408: {"model": ErrorEnvelope},
        415: {
            "model": ErrorEnvelope,
            "description": "Unsupported content encoding or invalid document.",
            "content": {
                "application/json": {
                    "example": {
                        "error": {
                            "code": "PDF_ENCRYPTED",
                            "message": "Hãy chọn bản PDF không mã hóa.",
                            "request_id": "example-request-id",
                        }
                    }
                }
            },
        },
    },
    openapi_extra={
        "requestBody": {
            "required": True,
            "description": "Raw PNG, JPEG or single-page PDF bytes. Detected from content.",
            "content": {
                media_type: {"schema": {"type": "string", "format": "binary"}}
                for media_type in (
                    "application/octet-stream",
                    "image/png",
                    "image/jpeg",
                    "application/pdf",
                )
            },
        }
    },
)
async def upload_document(
    request: Request,
    document_type: DocumentType,
    data_origin: Literal["synthetic", "sample"],
    provider: Literal["local", "gemini"] = "local",
    send_to_google: bool = False,
    model: Annotated[str | None, Query(min_length=1, max_length=100)] = None,
    filename: Annotated[str, Query(min_length=1, max_length=200)] = "document.png",
    idempotency_key: Annotated[str | None, Header(pattern=r"^[A-Za-z0-9_-]{1,96}$")] = None,
):
    limiter = request.app.state.upload_limiter
    borrower = object()
    try:
        limiter.acquire_on_behalf_of_nowait(borrower)
    except WouldBlock as exc:
        raise upload_error(
            request, 429, "UPLOAD_BUSY", "Đang nhận đủ số tài liệu. Vui lòng thử lại sau."
        ) from exc
    task = None
    try:
        data = await receive_upload(request, service(request).settings)
        filename = re.split(r"[/\\]", filename)[-1]
        filename = "".join(c for c in filename if c.isprintable()) or "document"
        # Keep the slot through preprocessing/persistence; no waiting upload queue.
        task = asyncio.create_task(
            run_in_threadpool(
                service(request).upload,
                data,
                document_type,
                data_origin,
                filename,
                idempotency_key,
                **(
                    {"provider": provider, "send_to_google": send_to_google, "model": model}
                    if provider != "local" or send_to_google or model is not None
                    else {}
                ),
            )
        )
        tasks = request.app.state.upload_tasks
        tasks.add(task)

        def complete(done):
            tasks.discard(done)
            limiter.release_on_behalf_of(borrower)
            if not done.cancelled():
                done.exception()  # Retrieve failures even if the HTTP task has been cancelled.

        task.add_done_callback(complete)
        return await asyncio.shield(task)
    finally:
        if task is None:
            limiter.release_on_behalf_of(borrower)


@router.get("/documents/{document_id}", response_model=DocumentDetail)
def document(request: Request, document_id: str, run_id: str | None = None):
    return service(request).detail(document_id, run_id)


@router.get("/documents/{document_id}/image", response_class=FileResponse)
def image(request: Request, document_id: str):
    return FileResponse(
        service(request).image_path(document_id),
        media_type="image/png",
        headers={"Cache-Control": "private, no-store", "X-Content-Type-Options": "nosniff"},
    )


@router.get("/documents/{document_id}/history", response_model=DocumentHistory)
def history(request: Request, document_id: str):
    return service(request).history(document_id)


@router.post("/documents/{document_id}/runs", response_model=DocumentDetail, status_code=202)
def reprocess(request: Request, document_id: str, body: ReprocessRequest):
    return service(request).reprocess(
        document_id, body.expected_run_id, body.provider, body.send_to_google, body.model
    )


@router.put("/documents/{document_id}/review", response_model=DocumentDetail)
def save_review(request: Request, document_id: str, body: ReviewRequest):
    return service(request).save_review(document_id, body)


@router.post("/documents/{document_id}/confirm", response_model=DocumentDetail)
async def confirm(request: Request, document_id: str, body: RevisionRequest):
    documents = service(request)
    result = await run_in_threadpool(documents.confirm_with_notice, document_id, body)
    if result.notice is not None and documents.settings.notification_mode != "disabled":
        await notify_safely(
            request.app.state.confirmation_notifier,
            result.notice,
            documents.settings.notification_timeout_seconds,
        )
    return result.detail


@router.get("/documents/{document_id}/export", response_model=ProductExportArtifact)
def export(request: Request, document_id: str, run_id: str, revision: Annotated[int, Query(ge=1)]):
    documents = service(request)
    artifact = documents.export_snapshot(
        document_id, RevisionRequest(run_id=run_id, expected_revision=revision)
    )
    # JSONResponse fully serializes and UTF-8 encodes here, in this sync route's
    # threadpool, after the snapshot connection has closed and before any receipt.
    response = JSONResponse(
        artifact.model_dump(mode="json"),
        headers={
            "Content-Disposition": (
                f'attachment; filename="document-{artifact.document_id}-r{artifact.revision}.json"'
            ),
            "Cache-Control": "no-store",
        },
    )
    documents.record_export(artifact, "json")
    return response


@router.get(
    "/documents/{document_id}/export/{format}",
    response_class=Response,
    responses={
        200: {
            "description": (
                "Confirmed XLSX workbook, editable A4 DOCX report, bounded PNG or editable "
                "16:9 PPTX presentation. All preserve "
                "invoice v1, all invoice v2 headers/items, application fields "
                "and snapshot metadata."
            ),
            "content": {
                mime: {"schema": {"type": "string", "format": "binary"}}
                for mime in (XLSX_MEDIA_TYPE, DOCX_MEDIA_TYPE, PNG_MEDIA_TYPE, PPTX_MEDIA_TYPE)
            },
            "headers": {
                "Content-Disposition": {
                    "schema": {"type": "string"},
                    "example": 'attachment; filename="document-synthetic-id-r3.xlsx"',
                },
                "Cache-Control": {"schema": {"type": "string", "const": "no-store"}},
                "X-Content-Type-Options": {"schema": {"type": "string", "const": "nosniff"}},
                "X-Request-ID": {"schema": {"type": "string"}},
            },
        },
        422: {
            "model": ErrorEnvelope,
            "description": (
                "Invalid request, invalid confirmed data, or XLSX text exceeds the cell limit "
                "after encoding, or PNG exceeds its 16M pixel budget. "
                "Use JSON for XLSX overflow; Word/Excel for PNG overflow."
            ),
            "content": {
                "application/json": {
                    "examples": {
                        "xlsx_cell_overflow": {
                            "value": {
                                "error": {
                                    "code": XLSX_OVERFLOW_CODE,
                                    "message": XLSX_OVERFLOW_MESSAGE,
                                    "request_id": "synthetic-xlsx-overflow",
                                }
                            }
                        },
                        "png_pixel_overflow": {
                            "value": {
                                "error": {
                                    "code": "EXPORT_TOO_LARGE",
                                    "message": PNG_OVERFLOW_MESSAGE,
                                    "request_id": "synthetic-png-overflow",
                                }
                            }
                        },
                    }
                }
            },
        },
    },
)
def export_binary(
    request: Request,
    document_id: str,
    format: Literal["xlsx", "docx", "png", "pptx"],
    run_id: Annotated[str, Query(min_length=1, pattern=r"^\S+$")],
    revision: Annotated[int, Query(ge=1)],
) -> Response:
    documents = service(request)
    artifact = documents.export_snapshot(
        document_id, RevisionRequest(run_id=run_id, expected_revision=revision)
    )
    if format == "pptx":
        payload = render_pptx(artifact)
        media_type = PPTX_MEDIA_TYPE
    elif format == "png":
        try:
            payload = render_png(artifact)
        except PngLimitError as exc:
            raise ProductError(422, "EXPORT_TOO_LARGE", PNG_OVERFLOW_MESSAGE) from exc
        media_type = PNG_MEDIA_TYPE
    elif format == "docx":
        payload = render_docx(artifact)
        media_type = DOCX_MEDIA_TYPE
    else:
        try:
            payload = render_xlsx(artifact)
        except XlsxCellLimitError as exc:
            raise ProductError(422, XLSX_OVERFLOW_CODE, XLSX_OVERFLOW_MESSAGE) from exc
        media_type = XLSX_MEDIA_TYPE
    filename = f"document-{artifact.document_id}-r{artifact.revision}.{format}"
    response = Response(
        payload,
        media_type=media_type,
        headers={"Content-Disposition": f'attachment; filename="{filename}"'},
    )
    documents.record_export(artifact, format)
    return response


@router.get("/insights", response_model=ProductInsights)
def insights(request: Request):
    return service(request).insights()
