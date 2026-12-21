# Hợp đồng mở rộng export — EX-01

Đặc tả [#129](https://github.com/teamfuturetime/document-inteligence/issues/129)
theo [#128](https://github.com/teamfuturetime/document-inteligence/issues/128).
EX-04 [#132](https://github.com/teamfuturetime/document-inteligence/issues/132) triển khai
API XLSX; #134 thêm DOCX, #136 thêm PNG và #138 thêm PPTX. Backend app 0.11.0
công bố `xlsx`, `docx`, `png`, `pptx` trên route binary. Web đã có đủ năm lựa chọn
qua #133/#135/#137/#139. Xem [runbook](export-runbook.md) và
[post-merge status](../reports/export-post-merge-140.md); final acceptance còn PENDING.

Nguồn triển khai:
[route JSON](../../backend/src/docintel/api/documents.py),
[DocumentService](../../backend/src/docintel/services/documents.py),
[identity gate](../../backend/src/docintel/api/identity.py),
[ErrorEnvelope](../../backend/src/docintel/api/models.py),
[exception handlers](../../backend/src/docintel/api/app.py).
Chi tiết file ở [format spec](export-formats.md), input synthetic ở
[acceptance cases](../testing/export-acceptance.md).

## HTTP additive và tương thích

Giữ `GET /api/v1/documents/{document_id}/export?run_id={run_id}&revision={revision}`:
HTTP200 `application/json`, body `ProductExportArtifact@1.0.0` cho Local/đơn đề nghị
hoặc `@2.0.0` cho invoice chi tiết từ #216, attachment
`document-{document_id}-r{revision}.json`, `Cache-Control: no-store` như hiện hành.
Không redirect sang XLSX, đổi body/schema hay bỏ các JSON guards.

Endpoint binary:

```text
GET /api/v1/documents/{document_id}/export/{format}?run_id={run_id}&revision={revision}
```

`format` lowercase thuộc `xlsx`, `docx`, `png`, `pptx`. `run_id` bắt buộc;
`revision` bắt buộc là integer >=1 và phải đúng latest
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

OpenAPI app 0.11.0 công bố enum `xlsx`, `docx`, `png`, `pptx`.
Format chưa hỗ trợ hoặc thiếu/sai query trả
422 `INVALID_REQUEST`. Server cũ chưa có route trả
404 `HTTP_ERROR` theo handler hiện hành; không gọi đó là lỗi export thành công.

## Lỗi và hành vi client

Giữ envelope JSON cả khi yêu cầu binary; không trả file giả hoặc body HTTP200 chứa lỗi:

```json
{
  "error": {
    "code": "EXPORT_TOO_LARGE",
    "message": "Nội dung vượt giới hạn ô Excel. Hãy tải bản JSON để giữ đầy đủ dữ liệu.",
    "request_id": "synthetic-xlsx-overflow"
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
| 422 EXPORT_TOO_LARGE | Text XLSX sau encoding vượt 32.767 UTF-16 code units trong một ô | Tải JSON với cùng `run_id` và `revision` để lấy dữ liệu đầy đủ; không cắt text, không có receipt XLSX |
| 422 EXPORT_TOO_LARGE | PNG layout cao >10000 hoặc vượt 16000000 pixels | `Nội dung quá dài để xuất PNG. Hãy chọn Word hoặc Excel.` Chọn DOCX/XLSX; không giảm quality hoặc crop |
| 500 INTERNAL_ERROR | Lỗi font/renderer/encode/persistence ngoài dự kiến | Envelope an toàn; giữ request ID để điều tra; không nói client đã nhận file |

Owner check đi trước kiểm run/revision/content để không leak tài liệu người khác.
GET tuân identity/session gate hiện hành; không tự thêm CSRF write header cho GET
hoặc bỏ auth vì tải file. Gate Origin chung nếu từ chối vẫn giữ lỗi 403 hiện hành.
Frontend dùng helper chung đọc `response.ok` trước blob, xử lý envelope, session generation,
abort/object-URL cleanup theo helper chung; không tự tải response sau logout/đổi user.

App 0.8.0 bổ sung response XLSX binary và chuẩn lỗi chung trong OpenAPI, đồng thời
bổ sung `422 EXPORT_TOO_LARGE` cho giới hạn ô XLSX và ví dụ lỗi trong OpenAPI.
Product/export schema 1.0.0/2.0.0 từ main và DB schema 2 giữ nguyên.

Ví dụ tải một revision đã xác nhận từ API local, với ID synthetic:

```sh
curl --fail --remote-header-name --remote-name \
  "http://127.0.0.1:8000/api/v1/documents/SYNTHETIC_ID/export/xlsx?run_id=SYNTHETIC_RUN&revision=3"
```

Session mode yêu cầu cookie của phiên hiện hành. Xem [contracts workflow](../../contracts/README.md).

## Ca HTTP dự kiến khi triển khai

| Case | Request/setup | Expected |
| --- | --- | --- |
| H-01 | I-BASE/A-BASE được persist/confirm; mỗi format đã bật | HTTP200, MIME/filename/cache/request-ID đúng; decoded payload đúng mapping |
| H-02 | revision bị thiếu, 0, âm, không integer; run_id thiếu; format=csv hoặc JSON uppercase | HTTP422 INVALID_REQUEST trên route mới đã có; không gọi renderer hoặc ghi event |
| H-03 | Request JSON endpoint cũ trên cùng run/revision | Body/schema/data/guards giữ tương thích; filename `.json`, không redirect |
| H-04 | Hai tài khoản session, tài liệu của account kia; hoặc cookie expired/revoked | 404 DOCUMENT_NOT_FOUND / 401 AUTH_REQUIRED tương ứng, không có bytes/metadata leak |
| H-05 | run cũ, revision cũ, latest run queued/failed, revision draft | Tương ứng STALE_RUN / REVISION_CONFLICT / RUN_NOT_READY / NOT_CONFIRMED |
| H-06 | PNG vượt pixel budget, font thiếu, serializer lỗi | 422 EXPORT_TOO_LARGE hoặc 500 INTERNAL_ERROR; JSON envelope, no attachment, không success event |
| H-07 | Text XLSX sau encoding đúng 32.767 hoặc vượt giới hạn UTF-16; lỗi renderer ngoài dự kiến | Đúng giới hạn trả HTTP200; vượt giới hạn trả 422 EXPORT_TOO_LARGE; lỗi renderer trả 500 INTERNAL_ERROR. Lỗi có request ID, không attachment/receipt XLSX; JSON cùng run/revision vẫn tải được |

H-01..H-07 là test-case IDs, không requirement IDs hoặc kết quả đã chạy.

## Snapshot persisted và thời điểm kiểm tra

EX-02 [#130](https://github.com/teamfuturetime/document-inteligence/issues/130) tách
`DocumentService.export_snapshot` (read transaction) và `record_export` (write transaction
ngắn sau encode). Route JSON đồng bộ chạy trong threadpool: chụp snapshot → tạo
`JSONResponse` đã encode đầy đủ → ghi receipt format `json` → trả response. Không còn
service `export` gộp việc lấy dữ liệu với ghi thành công trước serialize.

JSON/XLSX/DOCX/PNG/PPTX dùng luồng này. Chỉ truyền snapshot vào renderer,
gọi `record_export(snapshot, format)` sau khi có đủ
bytes và trước khi trả attachment. Không gọi receipt từ `finally` hoặc background task.
Không tăng version/API/schema/DB cho refactor giữ nguyên contract JSON này.

1. Bind identity một lần từ request: owner `local` trong local mode hoặc user ID lấy
   từ session DB. Không mutate singleton principal, không tin query/header owner.
2. Trong một transaction snapshot ngắn, lấy document có đúng owner; so `latest_run_id`
   với `run_id`; lấy run thuộc document, yêu cầu succeeded; lấy latest revision của
   run và so số revision. Giữ thứ tự/HTTP error codes ở bảng trên.
3. Kiểm `review_status=confirmed`, tính effective values bằng flag is_reviewed, kiểm
   validation và dựng FinalInvoiceData/FinalApplicationData bằng domain hiện hành.
   `is_reviewed=true, reviewed_value=null` là xóa; `0` không phải missing. Không đọc
   form, approved flag, gold hoặc prediction mới ngoài run đã kiểm để lấp trường thiếu.
4. Copy dữ liệu thành snapshot độc lập gồm toàn bộ ProductExportArtifact:
   document_type/schema_version/document_id/run_id/revision/data/review_status/
   provenance/exported_at. Metadata, filename và body đều từ snapshot này; không đọc
   lại latest data rời rạc ở renderer. `exported_at` là timestamp server khi chuẩn bị
   snapshot cho lần tạo file, không ngày nghiệp vụ hay thời điểm client save.
5. Kết thúc transaction trước render/encode. Renderer chỉ nhận snapshot, không giữ
   SQLite write lock/connection trong lúc layout. Đưa việc blocking/CPU layout ra
   khỏi event loop qua sync route/threadpool hoặc cơ chế bounded execution phù hợp
   implementation hiện có; không tạo queue/worker phân tán cho export.

Điểm nhất quán là **lúc snapshot được chấp nhận**. Request đã stale trước đó phải
bị chặn. Nếu save/reprocess xảy ra sau snapshot, file đang tạo vẫn thuộc đúng run/
revision đã chụp và phải ghi rõ chúng; không trộn dữ liệu revision mới vào file cũ.
Không hứa file là latest tại thời điểm người dùng nhận byte cuối. Lần xuất tiếp theo
phải kiểm guards lại; không cache/reuse snapshot giữa người dùng hoặc requests.
Không thêm DB migration hay persisted output chỉ để giữ snapshot render.

## Event exported và failure atomicity

Sau khi renderer tạo/encode **toàn bộ** file thành công (JSON cũng phải serialize
thành công), ghi một event `action=exported` trong transaction ngắn riêng, gắn đúng
document/run/revision đã snapshot và changes `{"format":"xlsx"}` (tương tự docx/png/
pptx/json). `occurred_at` của event là thời điểm ghi nhận tạo file thành công, có thể
sau exported_at trong artifact. Không đưa nội dung file/path/cookie vào changes.
Schema history cho phép changes dict nên không cần đổi export-data schema chỉ để
thêm format. Event cũ `{}` giữ nguyên, hiểu là JSON legacy; không rewrite lịch sử.
UI/history reader phải tương thích cả `{}` lẫn format mới khi được triển khai sau.

Chỉ trả HTTP200/attachment khi event commit được ACK. Render/font/encode/limit/validation
lỗi trước event → không event exported, không file một phần. Ghi event thất bại → lỗi
an toàn, cleanup bytes/temp, không trả success. Nếu DB commit có thể đã thành công
nhưng ACK mất, có thể còn event dù HTTP fail: không xóa/rewrite event để giả atomicity
xuyên network. Fault-injection tests phải phân biệt rollback thật với lost-ACK.
Không nói HTTP fail chắc chắn đồng nghĩa DB không có event trong trường hợp này.

`exported` nghĩa là server đã tạo file, **không chứng minh client tải/lưu thành công**.
Disconnect sau commit vẫn có event hợp lệ. GET retry có thể tạo event mới và timestamp
mới dù business data cùng revision; không hứa byte-identical output hay exactly-once
delivery/idempotency mới. Không tự retry khi session identity đổi. Cleanup temp file
không xóa source/persisted revision. Chưa có yêu cầu lưu artifact lâu dài hoặc delivery log.

## Ca snapshot/event dự kiến

| Case | Setup | Expected |
| --- | --- | --- |
| S-01 | Predicate owner/run/revision/status/validation lần lượt sai trước snapshot | Renderer không chạy; error đúng; không success event |
| S-02 | Save/reprocess được hold cho tới khi snapshot lấy xong rồi mới tiếp tục | File/metadata/event vẫn đúng snapshot ban đầu; request stale mới sau đó bị chặn; không hỗn hợp hai revisions |
| S-03 | UI dirty nhưng persisted confirmed hợp lệ; reviewed-null và amount0 được thử riêng | Dirty không vào artifact, null không fallback, zero giữ nguyên |
| S-04 | Render/encode lỗi; JSON serialization lỗi; XLSX/PNG overflow | Không exported event; error envelope an toàn, không attachment/partial file |
| S-05 | Event insert/commit rollback; commit thành công nhưng ACK lỗi | Rollback không event; lost-ACK có thể có event nhưng HTTP không báo success; không xóa source/history |
| S-06 | Success ở json/xlsx/docx/png/pptx; sau đó client disconnect hoặc retry | Mỗi lần tạo thành công ghi format đúng; event không nói saved/downloaded; retry có thể thêm event |
| S-07 | Render bị hold trong khi request khác cần DB/event loop | Không giữ write transaction hoặc block event loop suốt render; các request độc lập tiến triển trong giới hạn runtime |

S-01..S-07 bổ sung H/I/A/B cases. Coverage EX-02 cho JSON:

- [Snapshot/guards](../../backend/tests/test_export_snapshot.py): persisted confirmed,
  reviewed-null không fallback, Unicode/ID/tiền 0, hai loại tài liệu và headers JSON.
- [Receipt/fault injection](../../backend/tests/test_export_receipts.py): serialize,
  encode, insert, rollback trước commit và lost-ACK sau commit; giữ source/revision,
  error envelope, không attachment lỗi; retry có thể thêm receipt.
- [Concurrency](../../backend/tests/test_export_concurrency.py): barrier giữ encoder,
  kiểm connection snapshot đã đóng, health và save/confirm hoặc reprocess tiến triển;
  bytes/filename/event giữ run/revision cũ, request mới stale bị từ chối.

Đây là workflow tests với inference double, không native OCR/benchmark, không kiểm
renderer bốn định dạng, pixel overflow hoặc chứng minh client lưu file. Giữ các ca
đó cho issue renderer và nghiệm thu #140; kết quả lệnh/CI đúng SHA ghi trên PR của #130.
## Invoice v2 và XLSX

App 0.8.0 hợp nhất invoice v2 từ #216 với XLSX của #132. Workbook invoice v2 phải
giữ đầy đủ header và items theo [mapping](xlsx-invoice-v2.md); v1 và đơn đề nghị
giữ layout cũ. Schema JSON 1.0.0/2.0.0, guard và receipt ordering không đổi.

## DOCX — app 0.9.0

`GET /api/v1/documents/{document_id}/export/docx?run_id=...&revision=...` trả
`application/vnd.openxmlformats-officedocument.wordprocessingml.document` với
`attachment; filename="document-{document_id}-r{revision}.docx"`. JSON tiếp tục
dùng `/export`; XLSX tiếp tục dùng `/export/xlsx`. Không thêm selector Word trên
frontend trong #134; phần đó thuộc #135.

```sh
curl --fail --remote-header-name --remote-name \
  "http://127.0.0.1:8000/api/v1/documents/SYNTHETIC_ID/export/docx?run_id=SYNTHETIC_RUN&revision=3"
```

DOCX hỗ trợ invoice v1, invoice v2 đủ 21 header/tám trường mỗi item và đơn đề nghị.
Xem [mapping/null/layout/font](docx-invoice-v2.md) và
[native HTTP/readback/visual evidence](../reports/docx-export-134-2026-12-20.md).
Noto Sans cần có ở máy mở để pagination khớp; font không nhúng trong DOCX.

Route sync dùng chung service owner/session/latest/run/revision/confirmed/valid
guards. Snapshot đã tách khỏi DB connection trước renderer. DOCX được serialize
đủ trong BytesIO trước khi tạo Response, rồi receipt commit mới trả attachment.
Lỗi render/save/event/rollback trả safe envelope 500 không attachment; lost ACK
sau commit có thể còn receipt hợp lệ. Concurrent save/reprocess không đổi artifact
đã nhận, filename hoặc receipt. Các guards và lỗi Origin 403 hiện hành được giữ.

Không áp giới hạn ô XLSX cho DOCX: control-rich text có encoding dài hơn 32.767
vẫn được xuất đủ, đã có HTTP regression. Không thêm giới hạn/truncate DOCX mới.
Thay đổi này chỉ mở rộng binary API và app version; JSON schema 1.0.0/2.0.0 và
DB schema 2 không đổi. OpenAPI, frontend generated types và readiness examples
được sinh lại cùng API. Review/scope confirmation vẫn là gate nghiệm thu riêng.

## PNG — app 0.10.0

`GET /api/v1/documents/{document_id}/export/png?run_id=...&revision=...` trả
`image/png`, filename `document-{document_id}-r{revision}.png`. Đây là ảnh báo cáo
từ dữ liệu persisted đã xác nhận, không phải ảnh upload hoặc ảnh chụp frontend.
Hỗ trợ invoice v1, invoice v2 đủ 21 header/tám trường mỗi item theo persisted order
và đơn đề nghị; đủ chín metadata từ cùng snapshot.

```sh
curl --fail --remote-header-name --remote-name \
  "http://127.0.0.1:8000/api/v1/documents/SYNTHETIC_ID/export/png?run_id=SYNTHETIC_RUN&revision=3"
```

Renderer Pillow 12.3.0 dùng Noto Sans Regular/Bold đóng gói, kiểm hash/coverage;
không cần font OS hoặc network. Ảnh RGB trắng rộng1600px, cao tối đa10000px,
không quá16000000 pixels. Đo toàn bộ layout trước allocate. Overflow trả422
`EXPORT_TOO_LARGE` với message PNG ở bảng lỗi; không dùng giới hạn ô Excel,
không truncate/crop/thu nhỏ hoặc tự fallback. Font thiếu/corrupt/glyph ngoài coverage
trả safe500 trước allocation/receipt. Client có thể chọn Word/Excel thủ công.

Shared session/owner/run/revision/confirmed/valid guards giữ nguyên. Chỉ commit
receipt `png` sau encode hoàn chỉnh và trước attachment; lỗi render/encode/rollback
không có success receipt, lost ACK có thể còn receipt đã commit. Snapshot connection
đã đóng trước đo/vẽ; save/reprocess không trộn dữ liệu vào file đang tạo.
JSON schema 1.0.0/2.0.0 và DB schema 2 giữ nguyên. App version, OpenAPI, generated
frontend types và readiness examples đồng bộ; không thêm selector PNG trong #136.

Xem [mapping/layout/font policy](png-invoice-v2.md),
[font provenance/OFL](../../backend/src/docintel/exporting/fonts/README.md) và
[native HTTP, mapping/draw-input audit và kiểm trực quan](../reports/png-export-136-2026-12-20.md).
Decode PNG không phải OCR readback lossless; leader scope/review là gate riêng.

## PPTX — app 0.11.0

`GET /api/v1/documents/{document_id}/export/pptx?run_id=...&revision=...` trả
`application/vnd.openxmlformats-officedocument.presentationml.presentation`,
`attachment; filename="document-{document_id}-r{revision}.pptx"`, no-store,
nosniff và request ID. Query/auth/owner/latest/confirmed/valid guards dùng shared
pipeline; snapshot connection đóng trước render, full serialization trước receipt
format `pptx` commit và attachment. Render/serialize/rollback lỗi trả envelope an
toàn, không partial attachment/success receipt; lost commit ACK giữ semantics cũ.

Editable16:9 slides gồm cover metadata và dữ liệu đầy đủ invoice v1, application,
v2 đủ21 headers/tám fields mỗi item. Dài thì tiếp slides; không giới hạn ô Excel
hoặc pixel budget PNG. Font/glyph lỗi fail safe500, không rasterize hoặc truncate.
Xem [mapping, measurement, encoding và font requirements](pptx-invoice-v2.md).
OpenAPI/types/examples theo generator, JSON schemas/DB giữ nguyên. Không bật
frontend selector ở #138; phần đó thuộc #139. JSON/XLSX/DOCX/PNG không đổi route.

[Native HTTP/readback, toàn bộ33 slides render và visual findings](../reports/pptx-export-138-2026-12-20.md).

Web EX-11/#139 thêm [PowerPoint trong shared export flow](web-pptx-export.md), giữ
JSON mặc định, persisted identity, shared guards/session cancellation và manual retry.
