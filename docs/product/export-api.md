# Hợp đồng mở rộng export — EX-01

Trạng thái: thiết kế [#129](https://github.com/teamfuturetime/document-inteligence/issues/129)
theo [#128](https://github.com/teamfuturetime/document-inteligence/issues/128), chưa thêm
route/renderer/frontend. Baseline main `f10b35a`:
[route JSON](../../backend/src/docintel/api/documents.py),
[DocumentService](../../backend/src/docintel/services/documents.py),
[identity gate](../../backend/src/docintel/api/identity.py),
[ErrorEnvelope](../../backend/src/docintel/api/models.py),
[exception handlers](../../backend/src/docintel/api/app.py).
Chi tiết file ở [format spec](export-formats.md), input synthetic ở
[acceptance cases](../testing/export-acceptance.md).

## HTTP additive và tương thích

Giữ `GET /api/v1/documents/{document_id}/export?run_id={run_id}&revision={revision}`:
HTTP200 `application/json`, body `ProductExportArtifact@1.0.0`, attachment
`document-{document_id}-r{revision}.json`, `Cache-Control: no-store` như hiện hành.
Không redirect sang XLSX, đổi body/schema hay bỏ các JSON guards.

Thiết kế endpoint mới:

```text
GET /api/v1/documents/{document_id}/export/{format}?run_id={run_id}&revision={revision}
```

`format` lowercase thuộc `xlsx`, `docx`, `png`, `pptx` đã được triển khai ở các issue
tương ứng. `run_id` bắt buộc; `revision` bắt buộc là integer >=1 và phải đúng latest
persisted revision. Không request body, không nhận `data`/`approved`/owner từ client
để quyết định nội dung/quyền xuất. Không thêm `json` alias ở route mới.
Không nhận path/font/template tùy ý. Filename dùng server document ID và revision
đã kiểm, không dùng filename upload hoặc field người dùng để dựng header.

| format | HTTP200 Content-Type (không charset cho binary) | Content-Disposition |
| --- | --- | --- |
| xlsx | application/vnd.openxmlformats-officedocument.spreadsheetml.sheet | `attachment; filename="document-{document_id}-r{revision}.xlsx"` |
| docx | application/vnd.openxmlformats-officedocument.wordprocessingml.document | `attachment; filename="document-{document_id}-r{revision}.docx"` |
| png | image/png | `attachment; filename="document-{document_id}-r{revision}.png"` |
| pptx | application/vnd.openxmlformats-officedocument.presentationml.presentation | `attachment; filename="document-{document_id}-r{revision}.pptx"` |

Các response mới có `Cache-Control: no-store`, `X-Content-Type-Options: nosniff` và
`X-Request-ID` do middleware cấp; error cũng no-store. Chỉ gửi attachment sau khi
bytes đã render/encode hoàn chỉnh và event thành công đã commit. Không bắt đầu stream
HTTP200 rồi mới phát hiện overflow/validation failure. Không cache file theo URL/owner
hoặc lưu output lâu dài; buffer/temp cần cleanup cả success/failure/cancel.

Format chỉ xuất hiện trong OpenAPI/UI sau khi backend tương ứng có implementation
và tests. Trong EX-01, các route này **chưa tồn tại**: client không được giả định sẵn có.
Khi route mới được thêm, whitelist enum chỉ gồm formats triển khai; unknown/disabled
format hoặc thiếu/sai query trả 422 `INVALID_REQUEST`. Server cũ chưa có route trả
404 `HTTP_ERROR` theo handler hiện hành; không gọi đó là lỗi export thành công.

## Lỗi và hành vi client

Giữ envelope JSON cả khi yêu cầu binary; không trả file giả hoặc body HTTP200 chứa lỗi:

```json
{
  "error": {
    "code": "EXPORT_TOO_LARGE",
    "message": "Nội dung quá dài để xuất PNG. Hãy chọn Word hoặc Excel.",
    "request_id": "synthetic-request-129"
  }
}
```

`request_id` ở ví dụ chỉ synthetic; response thực phải có ID middleware và header khớp.
Không thêm stack, đường dẫn/font path hoặc cookie vào error. Không đính attachment
trên error response.

| HTTP / code | Điều kiện | Hành vi tiếp theo |
| --- | --- | --- |
| 401 AUTH_REQUIRED | Session thiếu/hết hạn/thu hồi trong session mode | Login rồi kiểm lại trạng thái; không tự replay tải sau đổi identity |
| 404 DOCUMENT_NOT_FOUND | Document không tồn tại hoặc khác owner | Thông báo chung, không tiết lộ tồn tại; không phân biệt bằng error/message |
| 409 STALE_RUN | run_id khác latest_run_id, kể cả run của tài liệu khác | Reload document/run mới; không fallback run cũ |
| 409 RUN_NOT_READY | Latest run chưa succeeded hoặc chưa có revision | Chờ trạng thái hoặc xử lý lỗi run, không render |
| 409 REVISION_CONFLICT | revision không khớp latest revision của latest run | Reload, đối chiếu trước khi thử xuất lại |
| 409 NOT_CONFIRMED | Latest revision vẫn draft | Review/lưu/xác nhận trước |
| 422 VALIDATION_FAILED | Bản persisted không đạt validation | Sửa/xác nhận bản hợp lệ; không bypass bằng approved=true |
| 422 INVALID_REQUEST | Thiếu/sai query hoặc format không trong whitelist mới | Sửa request; không retry cùng input lỗi |
| 422 EXPORT_TOO_LARGE | PNG layout vượt 16000000 pixels | Chọn DOCX/XLSX; không giảm quality hoặc crop |
| 500 INTERNAL_ERROR | Lỗi font/renderer/encode/persistence ngoài dự kiến | Envelope an toàn; giữ request ID để điều tra; không nói client đã nhận file |

Owner check đi trước kiểm run/revision/content để không leak tài liệu người khác.
GET tuân identity/session gate hiện hành; không tự thêm CSRF write header cho GET
hoặc bỏ auth vì tải file. Gate Origin chung nếu từ chối vẫn giữ lỗi 403 hiện hành.
Frontend ở issue sau đọc `response.ok` trước blob, xử lý envelope, session generation,
abort/object-URL cleanup theo helper chung; không tự tải response sau logout/đổi user.

Khi thực sự thêm API: tăng app minor version phù hợp additive contract, cập nhật
FastAPI response binary và errors trong OpenAPI, generator/generated schemas/types,
examples và endpoint tests đồng bộ theo [contracts workflow](../../contracts/README.md).
Giữ product/export schema1.0.0 và DB schema2 nếu không đổi cấu trúc; không thêm
migration chỉ vì định dạng file mới. EX-01 không tăng version hoặc sửa generated tay.

## Ca HTTP dự kiến khi triển khai

| Case | Request/setup | Expected |
| --- | --- | --- |
| H-01 | I-BASE/A-BASE được persist/confirm; mỗi format đã bật | HTTP200, MIME/filename/cache/request-ID đúng; decoded payload đúng mapping |
| H-02 | revision bị thiếu, 0, âm, không integer; run_id thiếu; format=csv hoặc JSON uppercase | HTTP422 INVALID_REQUEST trên route mới đã có; không gọi renderer hoặc ghi event |
| H-03 | Request JSON endpoint cũ trên cùng run/revision | Body/schema/data/guards giữ tương thích; filename `.json`, không redirect |
| H-04 | Hai tài khoản session, tài liệu của account kia; hoặc cookie expired/revoked | 404 DOCUMENT_NOT_FOUND / 401 AUTH_REQUIRED tương ứng, không có bytes/metadata leak |
| H-05 | run cũ, revision cũ, latest run queued/failed, revision draft | Tương ứng STALE_RUN / REVISION_CONFLICT / RUN_NOT_READY / NOT_CONFIRMED |
| H-06 | PNG vượt pixel budget, font thiếu, serializer lỗi | 422 EXPORT_TOO_LARGE hoặc 500 INTERNAL_ERROR; JSON envelope, no attachment, không success event |

H-01..H-06 là test-case IDs, không requirement IDs hoặc kết quả đã chạy.
