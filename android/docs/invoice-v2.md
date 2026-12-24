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

## Luồng ghi theo phiên bản (#224)

`ReviewUiState.canEdit` vẫn dành cho v1; v2 dùng `canEditInvoice` và chỉ mở
`canSave/canConfirm` khi snapshot hiện hành có đủ metadata năm trường chung.
Run lịch sử vẫn chỉ đọc. `ReviewRequests.save/revision` tiếp tục từ chối v2;
`InvoiceReviewRequests` và `saveInvoice/confirmInvoice` cung cấp giao thức đủ bảng,
CAS và kiểm ACK riêng. #225 mở `canExport` riêng cho snapshot v2 hiện hành,
confirmed, sạch và hợp lệ; không mở lại các request builder ghi legacy.
`AndroidReviewGateway.export` revalidate đủ bảng trước GET export. Base v1 không
được dùng để xuất detail v2 vừa nhận, kể cả khi năm trường chung/revision giống nhau.
V1 giữ đường ghi hiện hành. Save v2 nhận cả `fields={}` nếu bảng thay đổi,
giữ toàn bộ ordered rows/header edits, không tự retry. ACK sai hoặc không rõ phải
GET đối chiếu và chờ quyết định thủ công. `invoice_errors` thiếu/null không được
coi như đã kiểm tra hợp lệ để xác nhận; warnings không tự chặn xác nhận.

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
đối chiếu số GET export và event SQLite: thao tác xuất v2 rõ ràng tạo đúng một
receipt; base v1/detail v2 không khớp vẫn bị chặn trước GET export. V1 confirmed
giữ đúng một receipt. Fixture không chạy OCR hay gọi Google.

Lệnh build theo [Android README](../README.md). JVM/parser instrumentation là
controlled evidence; không chứng minh Google live hoặc đầy đủ picker→export.


## Read-only Android detail (#220)

ReviewPanel selects the v2 detail from the decoded invoice payload. Shared
Save/Confirm controls dispatch to the versioned protocol; legacy requests remain
v1-only. Historical runs use their selected
snapshot without binding a writable review gateway. UI state and request
boundaries reject historical snapshots and keep v2 out of legacy mutation builders;
the separate full-v2 export verifier is enabled by #225.

InvoiceAddress identifies a header field or a cell by row ID and field key.
InvoiceDisplayCell keeps machine, effective and persisted edit values separate.
The [local editor (#223)](invoice-editor.md) uses these addresses for RAM-only
drafts; #224 persists them through the typed revision protocol, and #225 verifies
the complete persisted v2 export before saving unchanged server bytes.
Historical snapshots remain read-only. The rendering layer never normalizes or
recalculates money.

The existing source viewer resolves only spans already carried by the selected
run. Cell addresses scope row evidence and selection, including shared spans.
The seven item columns scroll horizontally while the review page scrolls vertically.

## JSON export v2 (#225)

`ExportSchema` chọn `2.0.0` từ bảng thực tế của snapshot, không dựa provider/model;
hóa đơn và đơn đề nghị v1 giữ `1.0.0`. `ReviewExports.verify` kiểm đúng envelope,
document/run/revision, confirmed, provenance và timestamp có timezone hợp lệ.
Invoice v2 phải có đủ 21 trường header và `items`, không có key lạ hoặc thiếu.

Năm giá trị chung đối chiếu `snapshot.effective`; 16 giá trị bổ sung và ordered
items đối chiếu `snapshot.invoice.header/rows`, tức dữ liệu server đã resolve
persisted edits. Không đọc local draft hay dùng machine thay cho reviewed null.
Mỗi item có `line_no` từ 1 và bảy cells, đúng số lượng/thứ tự; mã sản phẩm trùng
được giữ. `row_id` chỉ dùng trong DocumentDetail/editor, không thuộc JSON export.
Quantity/tax rate là chuỗi thập phân nguyên dạng; money là Long không âm trong
giới hạn domain. Null, empty, zero và property bị thiếu được phân biệt. Không
chuẩn hóa lại nội dung xuất hoặc tính lại tổng/thuế/giảm giá trên Android.

Gateway dùng session lease hiện hành, GET đối chiếu trước và sau download.
Sau khi ghi qua ContentResolver, ViewModel GET lại trước khi báo thành công.
409 chỉ GET đối chiếu và chờ quyết định thủ công; không tự xuất lại hoặc ghi.
Reader vẫn giữ UTF-8, duplicate-key, depth48, node100000 và 2MiB budgets.
Xem [quy tắc vòng đời và giới hạn SAF](review-export.md#json-v2-và-documentsui-225)
và [lệnh kiểm thử không OCR](review-export-testing.md#json-v2-không-ocr-225).
## Hoàn tác xóa dòng (#288)

Editor giữ tối đa một dòng đã xóa trong RAM: row_id, vị trí và raw cells bất biến.
Xóa tiếp thay record; undo chèn lại dòng, giữ các chỉnh sửa hiện tại của dòng khác.
Nếu bảng đã đủ 200 dòng, thao tác báo lỗi và giữ draft cùng record hiện tại.
Save ACK, discard, nhận comparison, reload và đổi binding loại record; process mới không có record.
UI dùng `invoiceUndoAction()` để capture ticket/snapshot/epoch/draft, không giữ callback qua context mới.
Search tự tính lại trên ordered draft; undo không tự gửi request hoặc đánh dấu trường đã review.
## Bỏ chỉnh sửa cục bộ (#290)

Nút v2 mở dialog khi dirty, verified và không busy/conflict/export-pending.
Cancel/dismiss giữ nguyên bản nháp; confirm quay về persisted snapshot đang hiển thị,
xóa cả flat/invoice draft, input errors và undo/search transient state, không gọi API.
`invoiceDiscardAction()` là capability một lần gắn binding/epoch và identity của state;
sửa tiếp, ACK, comparison hoặc context mới làm dialog cũ mất hiệu lực.
Dialog chỉ ở composition RAM và đóng khi recreation; draft tiếp tục theo ViewModel.
Direct discard v2 cũng giữ gate uncertain-write/conflict. V1/navigation guard giữ luồng hiện có.

## Điều hướng ô (#292)

“Ô trước/Ô tiếp” đi theo thứ tự bảy cột của contract trong ordered rows; từ cột
cuối sang cột đầu dòng kế tiếp, chiều ngược lại tương ứng, không wrap ở hai đầu.
Chưa chọn ô thì Ô tiếp tới ô đầu; bảng rỗng vô hiệu hóa cả hai. Nhãn đích gồm
số dòng hiển thị và tên cột, identity luôn là `row_id + column`, không phải mã hàng.

Panel cuộn lazy row, đưa ô vào viewport ngang/dọc rồi mới focus editor hiện có.
TextFieldValue giữ raw text, selection và IME composition trong phiên nhập;
checkpoint selection khi chuyển ô chỉ ở composition RAM, không phải draft thứ hai.
Text/null/empty/zero/decimal và payload không đổi chỉ vì focus hoặc chọn text.
Xóa dòng loại đích cũ; undo không phục hồi callback. Search clear, discard,
snapshot mới và recreation reset yêu cầu focus; draft vẫn theo ViewModel RAM.
Session/epoch/draft guard kiểm lại sau cuộn và trước focus/restore selection,
giữ read-only/busy/conflict/uncertain-write/export-pending gates. Không gọi API.

Regression: `InvoiceCellNavigationTest`, `InvoiceCellNavigationContextTest`,
native `InvoiceCellNavigationUiTest` và `InvoiceCellNavigationHttpTest`.
Ca keyboard cần bật bàn phím mềm cho AVD có hardware keyboard; profile nhận
`editorLandscape=true` và `editorFontScale=1.3`. Khôi phục raw settings sau chạy.
Native HTTP dùng fixture synthetic `android_invoice_export_server.py` qua
`invoiceExportBaseUrl`, không thực thi Google/OCR. Automation không thay TalkBack QA.
