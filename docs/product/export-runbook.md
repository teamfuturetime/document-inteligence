# Xuất từng tài liệu đã xác nhận — EX-13 / #141

Áp dụng cho web local trên main `3ddf4cd6`: JSON, Excel (XLSX), Word (DOCX),
PNG và PowerPoint (PPTX). Mỗi lần xuất chỉ lấy **một tài liệu đang chọn**.
Implementation đã tích hợp; final acceptance #140 và #141 còn **PENDING**,
bao gồm bàn giao packet và quyết định của Owner/reviewer.
Xem [trạng thái sau merge và evidence](../reports/export-post-merge-140.md)
và [walkthrough #141](../reports/export-runbook-141.md).

## Thao tác từ upload đến tải file

1. Khởi động ứng dụng theo [README](../../README.md#bắt-đầu-từ-checkout-sạch).
   Trong **Xử lý tài liệu**, upload hóa đơn hoặc đơn đề nghị synthetic/sample
   được phép; xác nhận chính sách dữ liệu. Ví dụ hóa đơn
   `data/product/images/hoa_don_007.png`, đơn đề nghị
   `data/fixtures/images/fixture_001.png`; PDF một trang theo
   [hướng dẫn PDF](../operations/single-page-pdf.md).
2. Đợi OCR hoàn tất và mở lần xử lý mới nhất. Đối chiếu từng trường với ảnh;
   sửa dữ liệu, và nếu có invoice v2 thì đối chiếu cả header/bảng hàng.
   Điểm OCR chỉ để tham khảo. Dữ liệu máy và chỉnh sửa của người dùng tách riêng.
3. Bấm **Lưu nháp**, đợi server xác nhận lưu và hết trạng thái chưa lưu.
   Draft có autosave khi đủ điều kiện; bản confirmed không tự động lưu sửa đổi.
   Sửa bản confirmed rồi bấm **Lưu nháp** sẽ mở lại review ở trạng thái draft.
   Không lấy dữ liệu còn trên form làm bằng chứng đã persisted.
4. Sửa hết lỗi validation rồi bấm **Xác nhận bản lưu**. Đợi thông báo
   **Đã xác nhận bản lưu. Có thể xuất tệp.** Kiểm đúng tài liệu, latest run
   và revision; nếu có sửa tiếp thì phải lưu và xác nhận lại.
5. Trong **Định dạng xuất**, JSON là mặc định. Chọn format mong muốn;
   **đổi lựa chọn chưa gửi request và chưa tải file**.
6. Bấm nút tương ứng trong bảng dưới; đợi browser nhận file và kiểm thư mục
   tải xuống. Khi đang tải, controls liên quan bị khóa. Đổi format để lấy thêm
   một bản rồi chủ động bấm xuất; ứng dụng không tải hàng loạt.

| Lựa chọn | Nút khi chưa có lỗi | Nội dung và mục đích |
| --- | --- | --- |
| JSON | Xuất JSON đã xác nhận | Dữ liệu có cấu trúc cùng metadata/provenance, phù hợp trao đổi hoặc kiểm chính xác giá trị. Đây là lựa chọn mặc định. |
| Excel (XLSX) | Xuất Excel (XLSX) đã xác nhận | Workbook để đọc/đối chiếu dữ liệu: `Du lieu`, `Thong tin`; invoice v2 thêm `Hang hoa`, đủ 21 header và tám cột/item theo thứ tự đã lưu. |
| Word (DOCX) | Xuất Word (DOCX) đã xác nhận | Báo cáo A4 chỉnh sửa được, bảng nhãn–giá trị và metadata; nội dung dài đi qua nhiều trang. |
| PNG | Xuất PNG đã xác nhận | Một ảnh phiếu kết quả, nền trắng, rộng 1600px; chứa dữ liệu và metadata trong giới hạn kích thước. |
| PowerPoint (PPTX) | Xuất PowerPoint (PPTX) đã xác nhận | Báo cáo 16:9 chỉnh sửa được: thông tin xuất trước dữ liệu, có slide tiếp nối. Chỉ tài liệu đang chọn, không phải dashboard nhiều tài liệu. |

DOCX/PNG/PPTX là **báo cáo từ dữ liệu đã xác nhận**, không phục dựng bố cục,
chữ viết hoặc ảnh upload gốc. Không có batch/custom templates trong luồng này.
Runbook không mô tả Android export UI hoặc cloud/public deployment.

## Xác định đúng bản dữ liệu

File lấy từ snapshot persisted, confirmed, hợp lệ trên server; không lấy form
dirty, raw OCR hoặc tự lấp trường đã xóa bằng prediction. Tên file là
`document-{document_id}-r{revision}.{format}`; không dùng tên upload làm identity.

Kiểm `document_id` (tài liệu), `run_id` (lần xử lý), `revision` (bản sửa đổi),
`review_status=confirmed`, `document_type`, `schema_version`, `exported_at` và
`provenance.data_origin`/`provenance.prediction_source`. JSON/schema 1.0.0 áp dụng
Local invoice v1 và đơn đề nghị; invoice v2 chi tiết dùng 2.0.0. Version dữ liệu
khác version ứng dụng; đổi format không nâng schema hay tự tạo revision.

JSON dùng `/api/v1/documents/{document_id}/export`; binary dùng
`/api/v1/documents/{document_id}/export/{format}` với `xlsx|docx|png|pptx`.
Cả hai yêu cầu query `run_id` và `revision` đúng bản hiện hành.
Xem [API/snapshot/receipt](export-api.md); khi gọi HTTP thủ công, chỉ dùng session
của chính mình, không đưa cookies/tokens vào command history hoặc issue công khai.

Các format phải giữ cùng dữ liệu/identity khi xuất cùng bản, nhưng `exported_at`
có thể khác theo request. Snapshot đã được chấp nhận vẫn thuộc run/revision đó
dù sau đó có người lưu bản mới; file không được hứa là latest lúc nhận byte cuối.
Event `exported` trong history chứng minh server tạo file, không chứng minh browser
đã tải/lưu. Disconnect hoặc mất ACK có thể để lại event dù phía client báo lỗi.

## Null, zero, text và precision

- `is_reviewed=true, reviewed_value=null` là xóa có chủ đích, không fallback về
  prediction. Xóa trường bắt buộc làm validation lỗi và chặn xác nhận/xuất.
  `0` là giá trị hợp lệ khi domain cho phép, khác missing/null.
- Optional null của invoice v2 giữ nguyên trong JSON. XLSX để ô trống và ghi
  `xlsx.null.<path>=true` trong `Thong tin`; chuỗi rỗng dùng
  `xlsx.empty_text.<path>=true`. DOCX/PNG/PPTX thêm trạng thái
  `(chưa có giá trị)` hoặc `(chuỗi rỗng)` vào nhãn, ô value trống.
  Text literal `null` vẫn là text. UI normalization có thể chuyển ô rỗng thành null;
  không cam kết mọi empty-string state đều tạo được qua UI.
- Mã/số điện thoại giữ dạng text và số 0 đầu; ngày giữ ISO text. Decimal strings
  của quantity/tax rate giữ cả trailing zeros; không tính lại tổng, sort hoặc
  gộp item trùng mã. DOCX/PNG/PPTX ghi tiền bằng exact text.
- XLSX money numeric vượt 15 chữ số có thể mất precision sau Excel mở/lưu.
  Dùng exact text metadata (`data.total_amount_exact`, `<path>_exact`, precision
  flags/comment) hoặc JSON để đối chiếu; không lấy ô numeric làm nguồn exact.
  Chi tiết ở [XLSX v2 mapping](xlsx-invoice-v2.md).
- Bốn format báo cáo áp dụng encoding E chung: backslash được nhân đôi, control
  được hiện bằng escape theo [format spec](export-formats.md#encoding-text-dùng-chung-cho-bốn-định-dạng).
  JSON vẫn dùng JSON serialization, không áp E. Không sửa các escape thành dữ liệu
  suy đoán; dùng JSON khi cần kiểm giá trị gốc đã lưu.

Mapping chi tiết: [DOCX](docx-invoice-v2.md), [PNG](png-invoice-v2.md),
[PPTX](pptx-invoice-v2.md). Các kết quả kiểm thử và compatibility phải đọc đúng
source/environment trong evidence, không suy từ tên định dạng.
