# Đặc tả trình bày export — EX-01

Trạng thái: đặc tả cho [#129](https://github.com/teamfuturetime/document-inteligence/issues/129),
theo thiết kế owner đã giao tại [#128](https://github.com/teamfuturetime/document-inteligence/issues/128).
Chưa có renderer hoặc file sản phẩm của bốn định dạng mới. JSON hiện hành vẫn hoạt động.
Nguồn đối chiếu: main `f10b35a`, [DEFINITIONS và ProductExportArtifact](../../backend/src/docintel/domain/documents.py),
[FinalApplicationData](../../backend/src/docintel/domain/models.py),
[normalization](../../pipeline/src/document_pipeline/normalization.py).

## Dữ liệu và metadata chung

Mỗi file là một báo cáo cố định cho **một** `hoa_don` hoặc `don_de_nghi`.
Renderer chỉ đọc `ProductExportArtifact` của revision persisted, confirmed và hợp lệ;
không đọc form chưa lưu, raw OCR, ảnh nguồn hoặc gold. Không batch, line items,
custom template, phục dựng bố cục gốc hoặc Android export UI.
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

Control character không biểu diễn được trong Office XML hoặc không có glyph in được
trên PNG phải dùng escape reversible `\uXXXX` theo quy tắc bên dưới; không xóa ngầm.
Đây là trình bày của file, không thay đổi giá trị persisted hoặc JSON export.

## XLSX — cấu trúc workbook và kiểu ô

Triển khai dự kiến tại [#132](https://github.com/teamfuturetime/document-inteligence/issues/132)
bằng openpyxl; pin version/lock tương thích Python repo khi triển khai.
Workbook `.xlsx` có đúng hai sheet theo thứ tự `Du lieu`, `Thong tin`; không hidden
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
phải trở lại đúng literal text, không mất dấu hoặc thành kết quả tính.

Nếu giá trị có ký tự XML không biểu diễn được, dùng escape hiển thị `\uXXXX`
(và escape backslash thành `\\` trong chính chuỗi được escape để giải mã duy nhất).
Không xóa ngầm ký tự; quy tắc escape chỉ là trình bày, không sửa persisted data.
Áp dụng cùng quy tắc cho DOCX/PPTX/PNG khi cần. Chuỗi <=16000 Unicode code points của
review nằm trong cell budget; renderer vẫn phải kiểm giới hạn writer và fail có
envelope an toàn nếu không thể serialize đủ, tuyệt đối không truncate mặc định.

Kiểm khi triển khai: readback bằng openpyxl + inspect OOXML; xác minh 5/7 nhãn và
values, types, exact money metadata, formula safety và long text. Kiểm mở thực tế
Excel/LibreOffice với phiên bản được ghi nhận; readback thư viện chưa là visual evidence.

## DOCX — báo cáo A4 và nội dung dài

Triển khai dự kiến tại [#134](https://github.com/teamfuturetime/document-inteligence/issues/134)
bằng python-docx, pin version/lock lúc triển khai. File `.docx` là báo cáo A4 portrait
(210 × 297 mm), margin 20 mm bốn phía; không phụ thuộc khổ giấy mặc định của máy render.
Style dùng Noto Sans 11 pt, title 18 pt bold; ghi font family trong document styles.
Font thực tế và phiên bản Word/LibreOffice dùng để visual review phải được ghi nhận;
không coi tên font trong XML là bằng chứng font đã có trên máy người đọc.

Thứ tự nội dung: tiêu đề, loại/nguồn synthetic hoặc sample, bảng dữ liệu hai cột
`Trường` / `Giá trị`, rồi phần `Thông tin xuất` chứa đủ chín metadata chung.
Bảng dữ liệu rộng 170 mm, cột nhãn 50 mm và giá trị 120 mm, wrap text, căn top.
Hóa đơn có đúng 5 trường, đơn đề nghị đúng 7 trường theo mapping; tổng tiền in đủ
decimal digits, không số mũ. Metadata ID/timestamp có thể wrap, không cắt ID.
Không nhúng source image, HTML, macro, link tự động hoặc merge dữ liệu nhiều tài liệu.

Nội dung được chèn bằng text API đã escape XML, không chèn OOXML từ chuỗi người dùng.
Đặt row height tự động, không `exact` height; không dùng text box fixed-height.
Hàng dài **được phép tách qua trang**; không đặt `cantSplit` cho cả bảng/hàng nội dung
16000 ký tự. Header bảng lặp lại trên trang tiếp; nhãn luôn nhận diện được với phần
giá trị tương ứng. Tiêu đề giữ cùng phần đầu bảng, không ép toàn bảng lên một trang.
Footer số trang là field do template cố định sinh, không nhận field code từ dữ liệu.

Wrap ưu tiên ranh giới từ; token dài hơn chiều rộng cột phải có soft break trình bày
để không tràn lề. Soft break không thay persisted data. Khi đọc lại nội dung để so
đối, loại riêng các break do layout thêm, không dùng `.strip()`/whitespace collapse
để che mất chữ. Không dùng ellipsis, giảm font vô hạn hoặc bỏ phần cuối.
Chấp nhận nhiều trang; mẫu 16000 ký tự phải có sentinel cuối đọc được trên trang cuối.
Newline của input review đã normalize được kiểm trước renderer; không hứa giữ các
paragraph không còn trong artifact. Tất cả ngắt trang là layout của báo cáo mới.

Kiểm khi triển khai: đọc text/table/section từ ZIP OOXML và python-docx; kiểm A4,
nhãn, chín metadata, token dài, đủ Unicode/sentinel. Render Word hoặc LibreOffice
để kiểm mọi trang: không clipping/overlap/overflow, header đúng, trang cuối còn đủ
dữ liệu. Ghi tool/font versions và hash file render, không dùng parse test thay visual review.

## PNG — phiếu 1600 px, font và giới hạn

Triển khai dự kiến tại [#136](https://github.com/teamfuturetime/document-inteligence/issues/136)
bằng Pillow. PNG là một ảnh RGB nền trắng, chữ đen, rộng **1600 px**; chiều cao H
là số nguyên dương tính từ layout thực, **1600 × H <=16000000**, tức H <=10000 px.
Đây là budget ảnh output độc lập giới hạn upload; không nới upload hay lấy kích thước
ảnh nguồn làm output. Không crop/scale ảnh nguồn để làm phiếu.

Layout cố định: padding ngoài 64 px; vùng nội dung rộng 1472 px; title 48 px bold,
nhãn 32 px bold, giá trị 32 px regular, metadata 24 px regular; gap giữa các nhóm 24 px.
Thứ tự: title → đủ 5/7 nhóm nhãn–giá trị → `Thông tin xuất` với đủ chín metadata.
Tính height bao gồm ascent/descent, line spacing >=1.25 lần font size, mọi gap/padding
và metadata. Dùng đo glyph thực, không ước lượng theo số ký tự hoặc font mặc định OS.
Wrap ở khoảng trắng; token liền dài phải chia theo grapheme cluster phù hợp chiều rộng,
không tách dấu combining khỏi chữ. Không ellipsis, giảm font hoặc cắt phần cuối để vừa.

Font bắt buộc Noto Sans regular/bold có glyph tiếng Việt. Ở issue triển khai phải chọn
release/commit bất biến, lưu hai file font cần dùng cùng OFL/attribution và manifest
SHA-256 từng file + nguồn/version/license; không dùng URL `main` làm pin.
Nguồn lựa chọn: [Noto Sans metadata và license](https://github.com/google/fonts/tree/main/ofl/notosans)
và [Noto font releases](https://notofonts.github.io/). Manifest hash phải tính từ bytes
thực, không bịa hash hoặc lấy package version làm hash font. PR EX-01 không thêm font.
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

## PPTX — slide 16:9 và chia nội dung

Triển khai dự kiến tại [#138](https://github.com/teamfuturetime/document-inteligence/issues/138)
bằng python-pptx, pin version/lock khi triển khai. Kích thước slide **12192000 × 6858000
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

Layout phải đo text với đúng font/size/line-spacing và textbox width khả dụng, dành
chiều cao cho title/footer rồi mới phân bổ field. Giá trị ngắn đi cùng nhãn trên cùng
slide. Khi một field không vừa phần còn lại, chuyển sang slide mới; nếu dài hơn cả
một slide, chia thành nhiều đoạn vừa slide, lặp nhãn `Nội dung đề nghị (tiếp)` (hoặc
nhãn field tương ứng). Không để slide chỉ có nhãn mà không có đoạn giá trị đầu tiên.
Ưu tiên ranh giới từ; token dài phải wrap theo grapheme, giữ thứ tự và không mất chữ.
Các dấu `(tiếp)` và slide number là thông tin layout, không chèn vào giá trị persisted.

Nối các fragment theo thứ tự phải thu lại chuỗi artifact đầy đủ, gồm sentinel cuối;
chỉ loại các break layout đã ghi nhận, không normalize tùy ý để so sánh.
Không ellipsis, crop, text nằm ngoài shape/slide hoặc phụ thuộc PowerPoint tự sửa
overflow sau khi mở. Body font không giảm dưới 20 pt để tránh chia slide.
Không đặt giới hạn số slide tùy tiện khiến valid data bị truncate; nếu renderer không
thể hoàn tất thì trả lỗi an toàn, không deck một phần và không success event.

Kiểm khi triển khai: python-pptx/OOXML xác minh size/slide order/shape bounds/metadata,
nối fragments so với cả 5/7 giá trị. Render PowerPoint hoặc LibreOffice bằng font đã
ghi nhận; kiểm **mọi** slide, đặc biệt metadata, token dài và slide cuối. Shape bounds
đúng chưa chứng minh text không tràn; cần visual evidence với tool versions/file hashes.
