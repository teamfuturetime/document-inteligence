# PowerPoint report mapping và pagination — EX-10 / #138

PPTX lấy duy nhất detached `ProductExportArtifact` đã được shared snapshot guards
chấp nhận. Không đọc ảnh/OCR/form/client final data, sort/deduplicate, tính lại tổng
hoặc khôi phục reviewed null. Invoice v1/application giữ năm/bảy trường hiện hành.

## Mapping theo thứ tự

1. Slide `Thông tin xuất`: đủ chín metadata theo [spec](export-formats.md), cùng
   snapshot. Nếu cần, metadata tiếp tục trên slides trước mọi dữ liệu nghiệp vụ.
2. `Dữ liệu đã xác nhận`: DEFINITIONS order; v2 nối đủ16 InvoiceDetails headers
   để có21 header. Dùng cùng published labels như [DOCX mapping](docx-invoice-v2.md).
3. V2: một section `Dòng hàng {position} · STT {line_no}` cho mỗi persisted item,
   giữ thứ tự/mã trùng, đủ tám trường Item theo schema order. Section có thể tiếp
   tục qua nhiều slides. Empty items có thông báo riêng, không tạo item giả.

Optional null thêm `(chưa có giá trị)` vào nhãn và để ô value rỗng; empty string
thêm `(chuỗi rỗng)`. Zero hiển thị0; literal `null` giữ nguyên nhãn thường. IDs,
integer money, quantity/tax decimal strings được ghi bằng exact text, không float
hoặc scientific notation. Mapping guards đối chiếu domain HEAD/Item keys và
artifact data keys để schema drift fail an toàn thay vì bỏ field.

## Layout đo trước, không auto-fit

Slide đúng12192000×6858000 EMU (960×540pt,16:9), nền trắng, margin36pt.
Title28pt bold; labels/values20pt bold/regular; metadata/footer14pt. Font name
`Noto Sans` được đặt cho Latin/East Asian/complex-script runs. **Không nhúng font
trong PPTX**. Máy mở cần có đúng fonts để layout giống environment đã nghiệm thu.

Tái sử dụng bundled/hash-checked Noto Sans Regular/Bold và grapheme/encoding-token
aware measurement/wrap đã có của PNG; không dùng pixel budget PNG cho PPTX.
Pillow đo tại4px/pt với đúng face/size, gồm ink bearings/advance/font metrics.
Width có8% reserve cho Office engines; line advance lấy metrics và2pt leading.
Không ước lượng layout chỉ bằng số ký tự, không giảm font hoặc dùng auto-shrink.
Font thiếu/corrupt/hash mismatch/glyph ngoài coverage fail safe500, không thay
encoding policy hoặc render tofu. Xem [font provenance](../../backend/src/docintel/exporting/fonts/README.md).

Mỗi slide có editable hai-column table: label280pt/value608pt, cell padding8pt
ngang/3pt dọc. Body bắt đầu y132pt; dành vùng title/section heading và footer riêng.
Footer `document_id / r{revision}` được đo/wrap trước, có thể nhiều dòng; body giảm
theo chiều cao footer. Slide number nằm trong box riêng. Không cap số slides mới.

Field không vừa phần còn lại chuyển sang slide mới. Field lớn hơn body đầy đủ
chia thành consecutive value fragments; lặp nhãn có `(tiếp)`, không để label đứng
một mình. Grapheme clusters và token E không bị chẻ. Section heading cũng thêm
`(tiếp)` khi cần. Pagination metadata/continuation/slide numbers là layout, không
đưa vào artifact hoặc ghép vào giá trị gốc.

E chung áp **một lần** trước wrap cho mọi text. Các line breaks chỉ do layout dùng
OOXML `a:br`; source controls đã thành escaped text. Readback nối các fragments,
chỉ bỏ explicit soft breaks, phải thu lại E(s) nguyên vẹn, không trim/normalize.
Presentation có editable text boxes/tables, không ảnh chụp hoặc source image,
hyperlinks/external relationships/macros từ input. PDF render không chứng minh
editability; kiểm qua package/readback riêng.

## API và implementation

App0.11.0 nối `pptx` vào binary API inventory. Dùng python-pptx1.0.2
([upstream/Python support](https://pypi.org/project/python-pptx/1.0.2/)), pin/lock
bằng uv. Không đổi JSON schemas1.0.0/2.0.0 hoặc DB schema2.
`GET /api/v1/documents/{id}/export/pptx?run_id=...&revision=...` trả
`application/vnd.openxmlformats-officedocument.presentationml.presentation`,
canonical attachment `document-{id}-r{revision}.pptx`, no-store/nosniff/request ID.

Shared owner/session/latest/run/revision/confirmed/validation guards → detached
snapshot → full render/serialize → receipt format pptx commit → attachment.
Không giữ snapshot connection/write transaction khi layout/serialize. Render,
serialize hoặc rollback lỗi không success receipt; lost commit ACK có thể giữ
receipt mà HTTP vẫn fail. Không file partial/error-envelope attachment. Giữ
JSON/XLSX/DOCX/PNG semantics. Frontend selector thuộc #139, chưa bật trong #138.

Owner cho phép invoice v2 đầy đủ trong brief138. Reviewer **congtri2103** và
**canhtungdz** tự review/confirm; tài liệu không xác nhận thay họ hoặc cấp quyền merge.
