# DocumentDetail invoice v2 — #219

Backend `domain/invoice.py` và `domain/documents.py` là nguồn chuẩn, không phải
`contracts/examples/invoice-v2.json` (đó là export artifact). `ProductJson.decode`
đọc tối đa 2 MiB, kiểm UTF-8/duplicate keys/depth/node budget rồi gọi
`InvoiceMapping.fromWire`. V1 `hoa_don` và `don_de_nghi` có invoice null/absent vẫn
hoạt động; run Google succeeded thiếu bảng hoặc review có edits mồ côi bị từ chối.

## Interface cho #220, #223, #224 và #225

- `ProductDocument.invoice` / `ReviewSnapshot.invoice`: `InvoiceSnapshot?`.
  Có bảng nghĩa là phải dùng luồng v2, không lấy năm trường đơn làm toàn bộ hóa đơn.
- `machine.header`, `machine.rows`: giữ raw/normalized value, observation, confidence
  và evidence span IDs thật; không gán score/box mặc định. Map thiếu ô khác với ô
  có observation unknown; giá trị normalized null biểu diễn `DocumentValue.Missing`.
- `edits`: persisted `invoice_edits`, tách khỏi dữ liệu máy và local editor draft.
  Row IDs hex32, tối đa 200 dòng, không trùng ID trong mỗi bảng; mã sản phẩm được trùng.
- `header` / `rows`: giá trị hiệu lực. Thứ tự theo edits.rows; ghép máy bằng row_id,
  giữ dòng mới và loại dòng không còn trong edits. `lineNo` từ 1. Reviewed null/blank
  là xóa, không fallback máy. Quantity/tax rate giữ chuỗi thập phân; tiền nguyên/0
  giữ Long, số hóa đơn/mã thuế/sản phẩm giữ chuỗi, không bỏ số 0 đầu.
- `errors`, `warnings`, `runWarnings`: thông báo server, không biến warning thành
  điểm chất lượng. Chỉ tham chiếu evidence IDs đã có trong run.spans.

Parser không yêu cầu các dict ô phải chứa đủ khóa (backend cho phép dict thưa),
nhưng bắt buộc đúng cấu trúc header/rows/row_id/cells và các thuộc tính cell/edit
bắt buộc. Không chấp nhận key lạ, duplicate ID, quá số dòng, giá trị sai kiểu hoặc
unknown confidence có điểm. Collection từ parser không sửa tại chỗ; editor tạo
bản nháp riêng. Diagnostic strings của DTO mới không lộ dữ liệu ô.

Giới hạn raw/reviewed value là 2.048 Unicode code points theo backend, kể cả ký tự
ngoài BMP; các giới hạn text 16.000 cũng dùng cùng cách đếm. Giữ nguyên ngân sách
UTF-8 2 MiB, depth/node của reader và 65.536 bytes cho request sau JSON escaping.

## Chốt ghi tạm thời

`ReviewUiState.canEdit/canSave/canConfirm/canExport` giữ false với invoice v2.
`ReviewRequests.save/revision` cũng từ chối v2 để gateway không phát request năm
trường. `AndroidReviewGateway.export` từ chối cả base v2 trước GET detail và detail
v2 vừa revalidate trước GET export, ngay cả khi caller bỏ qua UI. Đây là cổng bàn
giao trước #224/#225. Local editor #223 không mở những cổng này.
Tuấn chỉ thay cổng khi luồng đủ bảng, CAS và export verification
đã sẵn sàng; không bỏ chốt chỉ để bật nút. V1 giữ đường ghi hiện hành.

## Kiểm tra

`InvoiceMappingTest` dùng map DocumentDetail synthetic cho decimal/zero/leading
zeros, duplicate product codes, new/deleted/reordered rows, explicit null,
normalization, malformed/limit/evidence/confidence và chặn ghi v2. Android
`InvoiceJsonTest` đọc asset `invoice219-detail.json` được tạo từ canonical backend
DocumentDetail models với dữ liệu synthetic, không lấy expected làm inference.
Kèm ProductJsonTest/ProductObjectReaderTest cho v1 và reader budgets.

`InvoiceUnicodeLimitsTest` và `InvoiceJsonTest` kiểm biên BMP/supplementary/mixed
2.048 và từ chối 2.049 cho cả raw/reviewed; backend canonical models kiểm cùng
cases trong `test_android_invoice_fixture.py`. `NativeInvoiceExportBoundaryTest`
gọi gateway trực tiếp qua `android_invoice_server.py` (loopback, alpha synthetic),
đối chiếu số GET export và event SQLite: cả hai đường v2 phải bằng 0, v1 confirmed
vẫn tạo đúng một receipt. Fixture không chạy OCR hay gọi Google.

Lệnh build theo [Android README](../README.md). JVM/parser instrumentation là
controlled evidence; không chứng minh Google live hoặc đầy đủ picker→export.


## Read-only Android detail (#220)

ReviewPanel selects the v2 detail from the decoded invoice payload. Legacy
review controls remain on the v1 panel. Historical runs use their selected
snapshot without binding a writable review gateway. UI state and request
boundaries reject historical and v2 snapshots for legacy mutations/exports.

InvoiceAddress identifies a header field or a cell by row ID and field key.
InvoiceDisplayCell keeps machine, effective and persisted edit values separate.
The [local editor (#223)](invoice-editor.md) uses these addresses for RAM-only
drafts; #224/#225 must preserve revision/CAS before enabling persistence/export.
Historical snapshots remain read-only. The rendering layer never normalizes or
recalculates money.

The existing source viewer resolves only spans already carried by the selected
run. Cell addresses scope row evidence and selection, including shared spans.
The seven item columns scroll horizontally while the review page scrolls vertically.
