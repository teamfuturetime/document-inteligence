# Đặc tả trình bày export — EX-01

Mở rộng owner ngày 19/12/2026 cho EX-04 / #132: invoice v2 xuất đầy đủ header
và bảng hàng theo [XLSX invoice v2 mapping](xlsx-invoice-v2.md). Phần hai sheet và
5/7 trường dưới đây tiếp tục áp dụng cho invoice v1 và đơn đề nghị; không được dùng
để bỏ qua các trường chi tiết của invoice v2.

Trạng thái: đặc tả cho [#129](https://github.com/teamfuturetime/document-inteligence/issues/129),
theo thiết kế owner đã giao tại [#128](https://github.com/teamfuturetime/document-inteligence/issues/128).
XLSX/DOCX/PNG/PPTX và web selectors đã tích hợp trên main3ddf4cd6; app0.11.0.
Xem [runbook](export-runbook.md), [mapping/pagination PPTX](pptx-invoice-v2.md) và
[implementation/acceptance status](../reports/export-post-merge-140.md).
JSON hiện hành vẫn hoạt động; final acceptance chưa hoàn tất. Nguồn chuẩn hiện hành:
[DEFINITIONS và ProductExportArtifact](../../backend/src/docintel/domain/documents.py),
[FinalApplicationData](../../backend/src/docintel/domain/models.py),
[normalization](../../pipeline/src/document_pipeline/normalization.py).

## Dữ liệu và metadata chung

Mỗi file là một báo cáo cố định cho **một** `hoa_don` hoặc `don_de_nghi`.
Renderer chỉ đọc `ProductExportArtifact` của revision persisted, confirmed và hợp lệ;
không đọc form chưa lưu, raw OCR, ảnh nguồn hoặc gold. Không batch, custom template,
phục dựng bố cục gốc hoặc Android export UI. Invoice v2 có đủ header/items trong
cả bốn format theo các mapping v2 riêng; bảng 5/7 fields dưới đây là v1/application.
Giữ MVP-04/MVP-05/MVP-06 và DATA-01 trong [SRS](../requirements/srs.md).

Thứ tự dưới đây là thứ tự DEFINITIONS; nhãn phải giữ nguyên dấu tiếng Việt.
Không bỏ trường, đổi tên field hoặc dùng thứ tự key tình cờ của JSON.

| Loại | field_id | Nhãn | Kiểu persisted / hiển thị |
| --- | --- | --- | --- |
| hoa_don | invoice_number | Số hóa đơn | text; giữ `0000123` |
| hoa_don | invoice_date | Ngày hóa đơn | ISO date text `YYYY-MM-DD` |
| hoa_don | seller_name | Đơn vị bán hàng | NFC text |
| hoa_don | total_amount | Tổng thanh toán | integer VND, `0..9007199254740991` |
| hoa_don | currency | Tiền tệ | text `VND` |
| don_de_nghi | full_name | Họ và tên | NFC text |
| don_de_nghi | student_id | Mã sinh viên | ASCII digit text; giữ `0000123456` |
| don_de_nghi | date_of_birth | Ngày sinh | ISO date text |
| don_de_nghi | class_name | Lớp | NFC text |
| don_de_nghi | faculty | Khoa | NFC text |
| don_de_nghi | request_content | Nội dung đề nghị | NFC text |
| don_de_nghi | request_date | Ngày làm đơn | ISO date text, không trước ngày sinh |

Đây là dữ liệu đã normalize NFC và gộp whitespace ở service; newline/tab trong input
review không phải paragraph persisted. Renderer wrap/ngắt trang từ chuỗi persisted,
không khôi phục newline đã mất, không normalize/diễn giải lại ngày hay tiền.
`0` là giá trị; null có chủ đích không được thay bằng prediction.
Tất cả field hiện bắt buộc: thiếu/xóa field phải bị chặn trước render.

Metadata lấy từ **cùng artifact**, không tự sinh ID hoặc provenance:

| Key | Nhãn trình bày | Giá trị |
| --- | --- | --- |
| document_type | Loại tài liệu | `hoa_don` / `don_de_nghi` |
| schema_version | Phiên bản dữ liệu | `1.0.0` |
| document_id | Mã tài liệu | server ID nguyên vẹn |
| run_id | Mã lần xử lý | server run ID nguyên vẹn |
| revision | Bản sửa đổi | số nguyên dương |
| review_status | Trạng thái review | `confirmed` |
| exported_at | Thời điểm xuất | timestamp ISO 8601 có timezone từ artifact |
| provenance.data_origin | Nguồn dữ liệu | `synthetic` hoặc `sample` |
| provenance.prediction_source | Nguồn dự đoán | giá trị thực trong artifact; không bịa engine/metrics |

Tiêu đề: `Báo cáo hóa đơn` hoặc `Báo cáo đơn đề nghị`. Hiện rõ nguồn synthetic/sample;
không gắn nhãn tài liệu thật hoặc nói confidence là xác suất đúng. Không đưa owner ID,
cookie, token, file path, DB path hay source image vào file. Tiền trên báo cáo văn bản
là chuỗi thập phân đầy đủ, không dấu phân nhóm/ký hiệu khoa học; `VND` là trường riêng.
Office strings phải là literal, không hyperlink tự động, field code, macro, formula
hoặc external relationship từ nội dung tài liệu.

### Encoding text dùng chung cho bốn định dạng

XLSX/DOCX/PNG/PPTX áp dụng cùng hàm trình bày E cho **mọi chuỗi** trong artifact,
kể cả chuỗi không có control, nhãn và metadata text. Không chọn mode theo nội dung,
format hoặc khả năng font. JSON hiện hành và giá trị persisted giữ nguyên; JSON
serializer tiếp tục dùng quy tắc JSON riêng, không áp dụng E trước/sau serialization.

E duyệt chuỗi Unicode scalar từ trái sang phải **một lần** sau normalization domain:

- Backslash U+005C luôn thành hai backslash `\\`, kể cả chuỗi chỉ có backslash hoặc
  literal escape như `\u0001`; không nhận diện literal này là control đầu vào.
- Tập S = U+0000..U+001F, U+007F..U+009F, U+FFFE và U+FFFF luôn thành `\uXXXX`:
  một backslash, chữ `u` thường và đúng bốn chữ số hex **hoa**, có số 0 đầu.
  Đây là tập cố định cho cả bốn format, gồm control và hai scalar XML 1.0 không cho phép.
- Mọi scalar còn lại giữ nguyên, kể cả Unicode ngoài BMP; không tự thêm escape theo
  glyph/font. Thiếu glyph phải fail an toàn theo format. Surrogate đơn lẻ không phải
  Unicode scalar: fail an toàn nếu tới renderer, không xóa hoặc thay bằng ký tự khác.

Các token vừa sinh không được đưa lại qua E. Ví dụ input A + U+0001 + B cho text
`A\u0001B` (8 ký tự); input A + backslash + u0001 + B cho `A\\u0001B` (9 ký tự).
Input một backslash cho `\\` (2 ký tự). Inline code ở đây là text thực, không phải
JSON/Python literal; mỗi dấu `\` hiển thị là một U+005C.

Decoder D đọc từ trái sang phải: `\\` → một U+005C; `\uXXXX` → scalar thuộc S;
scalar thường giữ nguyên. Chỉ chấp nhận hai token này với hex hoa thuộc S;
backslash cuối/escape lạ/control chưa escape là lỗi encoding. Decode **một lần**,
không diễn giải tiếp kết quả có dạng literal escape. Vì mọi backslash nguồn đều
được nhân đôi, mỗi backslash trong output bắt đầu đúng một token; do đó
`D(E(s)) = s` và hai chuỗi nguồn khác nhau không thể có cùng E(s), kể cả khi xuất
ở các request độc lập. Không cần marker/mode bên ngoài.

E là text logic trước XML escaping/OOXML writer hoặc draw PNG. XML entities và
escape riêng của thư viện/container phải được đọc lại thành đúng E(s), không là
một lớp encoding sản phẩm khác. Khi đối chiếu, lấy text logic của ô/bảng/slide,
loại riêng break layout đã ghi nhận, nối fragment rồi mới D một lần so với artifact.
PNG đo/vẽ cùng E(s); kiểm layout text và visual, không coi OCR ảnh là decoder lossless.
Layout không chèn break vào giữa một token escape; không sửa persisted/JSON để vừa file.

Giới hạn 16000 code points là của input persisted, **không phải** độ dài E(s).
Output có thể dài gấp sáu lần; phải kiểm budget writer/layout sau encoding. Không
truncate, đổi encoding theo chuỗi hoặc bỏ backslash để vừa; nếu vượt khả năng format
thì trả lỗi an toàn, không file một phần hoặc success event (PNG theo EXPORT_TOO_LARGE).

## XLSX — cấu trúc workbook và kiểu ô

EX-04 [#132](https://github.com/teamfuturetime/document-inteligence/issues/132)
dùng openpyxl 3.1.5 theo backend lockfile.
Workbook v1 `.xlsx` có đúng hai sheet theo thứ tự `Du lieu`, `Thong tin`; không hidden
sheet, macro, công thức, external link hoặc ảnh nguồn.

`Du lieu`: hàng 1 là các nhãn trong bảng mapping; hàng 2 là đúng một dòng dữ liệu.
Hóa đơn có A1:E2; đơn đề nghị A1:G2. Không thêm cột metadata vào sheet này.
Header bold, freeze A2, wrap text, căn top; chiều rộng cột hữu hạn, không merge cells.
Long text phải lưu đủ trong ô dù viewport Excel cần formula bar để đọc hết;
không hứa toàn bộ chuỗi 16000 ký tự nhìn thấy cùng lúc trong một hàng.
Hướng dẫn dùng DOCX để đọc/in nội dung dài. Không cắt giá trị để vừa row height.

`Thong tin`: hàng 1 `Khóa`, `Giá trị`; tiếp theo là chín key metadata đúng thứ tự
trong bảng trên. Key dùng đường dẫn dotted, value là text trừ revision là numeric integer.
Hóa đơn thêm `data.total_amount_exact`: decimal text đầy đủ lấy từ integer persisted,
và `xlsx.amount_precision`: `exact_numeric` khi tiền <=999999999999999,
`use_exact_text` khi lớn hơn. Đây là metadata trình bày XLSX, không thêm field vào
ProductExportArtifact hay JSON schema.

| Nhóm ô | Loại ô / format | Tiêu chí đọc lại |
| --- | --- | --- |
| Text, ID, currency, date, timestamp, metadata strings | OOXML string, number format `@` | Giữ dấu/NFC, số 0 đầu, ISO date; không Excel date serial |
| total_amount | Numeric integer, format `0` | `0` vẫn numeric; không string có dấu phân nhóm hoặc float conversion từ text |
| revision | Numeric integer, format `0` | Khớp artifact |

Excel có [giới hạn chính xác 15 chữ số](https://support.microsoft.com/en-us/excel/keeping-leading-zeros-and-large-numbers).
Không thu hẹp domain JSON để né giới hạn này. Với tiền >999999999999999, vẫn có numeric
cell cho tính toán gần đúng, nhưng phải thêm Excel cell comment và dòng cảnh báo rõ
trong `Thong tin`: `Excel có thể làm tròn số tiền; dùng data.total_amount_exact hoặc JSON
để lấy giá trị đầy đủ.` Ô exact text là nguồn đối chiếu lossless, kể cả sau Excel
open/save. Không tuyên bố numeric cell của Excel giữ chính xác miền 16 chữ số.
Kiểm riêng XML numeric, text exact và hành vi ứng dụng Office khi nghiệm thu.

Mọi chuỗi, kể cả bắt đầu bằng `=`, `+`, `-`, `@`, phải được ghi với kiểu string rõ ràng;
number format `@` **một mình không đủ** nếu writer đã nhận là formula.
Không thêm apostrophe vào dữ liệu, không evaluate, không sinh hyperlink từ URL.
Đọc lại bằng `data_only=False` phải không có cell type `f`; kiểm XML không có `<f>`.
Ngày `2026-12-09`, ID `0000123`, `=1+1`, `+SUM(A1:A2)`, `-1+2`, `@SUM(A1:A2)`
phải trở lại đúng E(literal text), rồi D thu lại artifact, không mất dấu hoặc thành kết quả tính.

Mọi text cell dùng E ở mục chung, bao gồm literal-escape-only/backslash-only.
Readback phải bằng E(s), decode một lần phải bằng s. Kiểm cả giới hạn 32767 ký tự/ô
của Excel (đơn vị UTF-16) và giới hạn writer trên **text sau encoding**; input <=16000 vẫn có thể
vượt budget sau E. Nếu không thể serialize đủ, fail với envelope an toàn, không
truncate hoặc đổi giá trị; JSON hiện hành vẫn giữ nguyên.

Kiểm khi triển khai: readback bằng openpyxl + inspect OOXML; xác minh 5/7 nhãn và
values, types, exact money metadata, formula safety và long text. Kiểm mở thực tế
Excel/LibreOffice với phiên bản được ghi nhận; readback thư viện chưa là visual evidence.

## DOCX — báo cáo A4 và nội dung dài

Triển khai tại [#134](https://github.com/teamfuturetime/document-inteligence/issues/134)
bằng python-docx 1.2.0, pin version/lock. Invoice v2 theo
[mapping DOCX v2](docx-invoice-v2.md), bổ sung đủ 21 header và tám trường mỗi item;
v1/application giữ layout sau. File `.docx` là báo cáo A4 portrait
(210 × 297 mm), margin 20 mm bốn phía; không phụ thuộc khổ giấy mặc định của máy render.
Style dùng Noto Sans 11 pt, title 18 pt bold; ghi font family trong document styles.
Font thực tế và phiên bản Word/LibreOffice dùng để visual review phải được ghi nhận;
không coi tên font trong XML là bằng chứng font đã có trên máy người đọc.

Thứ tự nội dung: tiêu đề, loại/nguồn synthetic hoặc sample, bảng dữ liệu hai cột
`Trường` / `Giá trị`, rồi phần `Thông tin xuất` chứa đủ chín metadata chung.
Bảng dữ liệu rộng 170 mm, cột nhãn 50 mm và giá trị 120 mm, wrap text, căn top.
Hóa đơn v1 có đúng 5 trường, đơn đề nghị đúng 7 trường theo mapping; tổng tiền in đủ
decimal digits, không số mũ. Metadata ID/timestamp có thể wrap, không cắt ID.
Không nhúng source image, HTML, macro, link tự động hoặc merge dữ liệu nhiều tài liệu.

Nội dung qua E chung rồi chèn bằng text API đã escape XML, không chèn OOXML từ chuỗi người dùng.
Đặt row height tự động, không `exact` height; không dùng text box fixed-height.
Hàng dài **được phép tách qua trang**; không đặt `cantSplit` cho cả bảng/hàng nội dung
16000 ký tự. Header bảng lặp lại trên trang tiếp; nhãn luôn nhận diện được với phần
giá trị tương ứng. Tiêu đề giữ cùng phần đầu bảng, không ép toàn bảng lên một trang.
Footer số trang là field do template cố định sinh, không nhận field code từ dữ liệu.
Implementation chia nội dung dài thành các fragment có nhãn tiếp nối, giữ từng
fragment vừa trang và các hàng ngắn v2 nguyên vẹn; không giữ cả bảng trên một trang.

Wrap ưu tiên ranh giới từ; token dài hơn chiều rộng cột phải có soft break trình bày
để không tràn lề. Soft break không thay persisted data. Khi đọc lại nội dung để so
đối, loại riêng các break do layout thêm, decode D một lần, không dùng `.strip()`/whitespace collapse
để che mất chữ. Không dùng ellipsis, giảm font vô hạn hoặc bỏ phần cuối.
Chấp nhận nhiều trang; mẫu 16000 ký tự phải có sentinel cuối đọc được trên trang cuối.
Newline của input review đã normalize được kiểm trước renderer; không hứa giữ các
paragraph không còn trong artifact. Tất cả ngắt trang là layout của báo cáo mới.

Kiểm khi triển khai: đọc text/table/section từ ZIP OOXML và python-docx; kiểm A4,
nhãn, chín metadata, token dài, đủ Unicode/sentinel. Render Word hoặc LibreOffice
để kiểm mọi trang: không clipping/overlap/overflow, header đúng, trang cuối còn đủ
dữ liệu. Ghi tool/font versions và hash file render, không dùng parse test thay visual review.
Evidence #134: [bảy HTTP downloads, readback và 34 trang LibreOffice](../reports/docx-export-134-2026-12-20.md).

## PNG — phiếu 1600 px, font và giới hạn

Triển khai tại [#136](https://github.com/teamfuturetime/document-inteligence/issues/136)
bằng Pillow 12.3.0. PNG là một ảnh RGB nền trắng, chữ đen, rộng **1600 px**; chiều cao H
là số nguyên dương tính từ layout thực, **1600 × H <=16000000**, tức H <=10000 px.
Đây là budget ảnh output độc lập giới hạn upload; không nới upload hay lấy kích thước
ảnh nguồn làm output. Không crop/scale ảnh nguồn để làm phiếu.

Đo/wrap/draw text E(s) theo encoding chung, kể cả khi chỉ có literal backslash;
không chọn escape riêng theo glyph PNG hoặc chỉ khi chuỗi có control.

Layout cố định: padding ngoài 64 px; vùng nội dung rộng 1472 px; title 48 px bold,
nhãn 32 px bold, giá trị 32 px regular, metadata 24 px regular; gap giữa các nhóm 24 px.
Thứ tự: title → đủ 5/7 nhóm nhãn–giá trị → `Thông tin xuất` với đủ chín metadata.
Invoice v2 có đủ21 header, sau đó mỗi item một block dọc đủ8 trường theo persisted
order/line_no rồi metadata; xem [mapping/null/precision](png-invoice-v2.md).
Tính height bao gồm ascent/descent, line spacing >=1.25 lần font size, mọi gap/padding
và metadata. Dùng đo glyph thực, không ước lượng theo số ký tự hoặc font mặc định OS.
Wrap ở khoảng trắng; token liền dài phải chia theo grapheme cluster phù hợp chiều rộng,
không tách dấu combining khỏi chữ. Không ellipsis, giảm font hoặc cắt phần cuối để vừa.

Font Noto Sans regular/bold 2.008 có glyph tiếng Việt được pin tại official commit
`ffebf8c1ee449e544955a7e813c54f9b73848eac`, không phải URL `main`.
[Package resources, OFL/attribution và manifest](../../backend/src/docintel/exporting/fonts/README.md)
ghi nguồn/version/license, SHA-256 thực của từng font và cmap coverage. Installed-wheel
test xác minh assets và loader ngoài checkout. Runtime không tìm font OS hoặc tải mạng.
Không silent fallback sang Arial/default font; thiếu font/hash không khớp/glyph không
render được phải fail trước khi trả ảnh và không ghi `exported` thành công.

Đo và wrap **trước** cấp phát raster toàn bộ. Nếu H >10000 hoặc pixel product vượt
16000000, trả HTTP422 code `EXPORT_TOO_LARGE` bằng ErrorEnvelope hiện hành, message
`Nội dung quá dài để xuất PNG. Hãy chọn Word hoặc Excel.` Không trả PNG một phần,
không file attachment lỗi, không ghi event exported. H=10000 là hợp lệ;
H=10001 phải fail kể cả encoder có thể tạo ảnh. Kiểm font/measurement cùng cấu hình
giữa bước preflight và draw để tránh measure nhỏ nhưng draw tràn.

Kiểm khi triển khai: decode ảnh output bằng Pillow, kiểm width/height/pixel product,
nền trắng và chế độ màu; kiểm layout bounds của từng dòng gồm metadata; visual review
dấu tiếng Việt/ID/tiền/sentinel. Có boundary test H=9999/10000/10001 ở bước layout
và ít nhất một input persisted thật vượt budget; không chỉ mock chiều cao rồi gọi đó
là visual evidence. Font lỗi và encode lỗi phải không tạo success event hoặc lưu ảnh lâu dài.
Evidence #136: [bảy HTTP PNG, mapping/draw-input audit và 23 vùng kiểm trực quan](../reports/png-export-136-2026-12-20.md).
Height native gần ngưỡng là9969, exact10000 kiểm bằng unit test. Scope invoice v2
vẫn chờ nhóm trưởng xác nhận; evidence không thay PR approval hoặc nghiệm thu.

## PPTX — slide 16:9 và chia nội dung

Đã triển khai tại [#138](https://github.com/teamfuturetime/document-inteligence/issues/138)
bằng python-pptx; pin/lock hiện hành trong backend. Xem [mapping v1/v2](pptx-invoice-v2.md)
cho headers/items và pagination chi tiết. Kích thước slide **12192000 × 6858000
EMU** (13⅓ × 7½ inch, 16:9); không dùng kích thước template mặc định.
Nền trắng, Noto Sans; title 28 pt bold, field label 20 pt bold, value 20 pt regular,
metadata/footer 14 pt. Margin 0.5 inch, giữ vùng footer riêng; mọi shape nằm trong slide.
Không dùng auto-shrink để nhét nội dung, không rasterize slide từ ảnh source.

Slide đầu: title loại tài liệu và phần `Thông tin xuất` với đầy đủ chín metadata chung;
timestamp/IDs giữ nguyên. Nếu metadata vượt vùng, tạo slide metadata tiếp trước slide
dữ liệu, cùng nhãn `Thông tin xuất (tiếp)`; không bỏ provenance để vừa trang.
Các slide sau là nhóm nhãn–giá trị theo thứ tự 5/7 trường, có title loại tài liệu,
footer `document_id / r{revision}` và số thứ tự slide. Footer là literal template,
không hyperlink hoặc mã do client cấp.

Mọi textbox dùng E chung; chia slide theo text sau encoding, giữ nguyên token escape.
Layout phải đo text với đúng font/size/line-spacing và textbox width khả dụng, dành
chiều cao cho title/footer rồi mới phân bổ field. Giá trị ngắn đi cùng nhãn trên cùng
slide. Khi một field không vừa phần còn lại, chuyển sang slide mới; nếu dài hơn cả
một slide, chia thành nhiều đoạn vừa slide, lặp nhãn `Nội dung đề nghị (tiếp)` (hoặc
nhãn field tương ứng). Không để slide chỉ có nhãn mà không có đoạn giá trị đầu tiên.
Ưu tiên ranh giới từ; token dài phải wrap theo grapheme, giữ thứ tự và không mất chữ.
Các dấu `(tiếp)` và slide number là thông tin layout, không chèn vào giá trị persisted.

Nối các fragment theo thứ tự phải thu lại E(s) đầy đủ, gồm sentinel cuối;
chỉ loại các break layout đã ghi nhận rồi D một lần thu lại chuỗi artifact,
không normalize tùy ý để so sánh.
Không ellipsis, crop, text nằm ngoài shape/slide hoặc phụ thuộc PowerPoint tự sửa
overflow sau khi mở. Body font không giảm dưới 20 pt để tránh chia slide.
Không đặt giới hạn số slide tùy tiện khiến valid data bị truncate; nếu renderer không
thể hoàn tất thì trả lỗi an toàn, không deck một phần và không success event.

Kiểm khi triển khai: python-pptx/OOXML xác minh size/slide order/shape bounds/metadata,
nối fragments so với cả 5/7 giá trị. Render PowerPoint hoặc LibreOffice bằng font đã
ghi nhận; kiểm **mọi** slide, đặc biệt metadata, token dài và slide cuối. Shape bounds
đúng chưa chứng minh text không tràn; cần visual evidence với tool versions/file hashes.
