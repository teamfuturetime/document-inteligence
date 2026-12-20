# Ca nghiệm thu synthetic cho export — EX-01

Đặc tả input → output của [#129](https://github.com/teamfuturetime/document-inteligence/issues/129),
theo [mapping/layout](../product/export-formats.md). Các ca dưới **chưa chạy renderer**;
JSON block là input thiết kế cho `ProductExportArtifact`, không file export đã tạo,
không OCR evidence/benchmark hay receipt người dùng đã tải file.
ID/timestamp và tên tổ chức/người hoàn toàn synthetic, không trỏ tới DB đang chạy.
`prediction_source=model` minh họa contract service hiện hành, không chứng minh inference.

## Hóa đơn: input chuẩn I-BASE

```json
{
  "document_type": "hoa_don",
  "schema_version": "1.0.0",
  "document_id": "00000000000000000000000000000129",
  "run_id": "00000000000000000000000000001129",
  "revision": 2,
  "data": {
    "invoice_number": "0000123",
    "invoice_date": "2026-12-09",
    "seller_name": "Công ty Mẫu Ánh Dương",
    "total_amount": 0,
    "currency": "VND"
  },
  "review_status": "confirmed",
  "provenance": {
    "data_origin": "synthetic",
    "prediction_source": "model"
  },
  "exported_at": "2026-12-09T02:00:00Z"
}
```

Mỗi case bắt đầu từ bản sao I-BASE; chỉ thay field được nêu. Mọi format vẫn giữ
5 nhãn/values theo DEFINITIONS và chín metadata trong artifact tương ứng.

| Case | Input / biến thể | Output mong đợi và cách kiểm khi triển khai |
| --- | --- | --- |
| I-01 | I-BASE | XLSX `Du lieu!A1:E1` = Số hóa đơn, Ngày hóa đơn, Đơn vị bán hàng, Tổng thanh toán, Tiền tệ; A2=`0000123` text, B2=`2026-12-09` text, C2 đủ dấu, D2=0 numeric, E2=`VND` text. DOCX/PNG/PPTX hiển thị đủ 5 cặp, tiền `0`, không trống/false/null. JSON giữ data và integer 0. |
| I-02 | total_amount=999999999999999 | Numeric XLSX format `0`, exact metadata=`999999999999999`, precision=`exact_numeric`; ba báo cáo văn bản đủ 15 digits, không số mũ. Parse và mở Office kiểm giá trị. |
| I-03 | total_amount=9007199254740991 | Miền domain hợp lệ. XLSX D2 vẫn numeric; Thong tin có exact text `9007199254740991`, `use_exact_text` và cảnh báo/comment về precision; text exact tồn tại qua Office open/save. DOCX/PNG/PPTX và JSON đủ 16 digits. Không đòi numeric Excel giữ chính xác toàn bộ 16 digits. |
| I-04 | Lần lượt seller_name=`=1+1`, `+SUM(A1:A2)`, `-1+2`, `@SUM(A1:A2)` | Bốn lần xuất độc lập. XLSX C2 giữ literal, không type `f`/OOXML `<f>`/external link; không thêm apostrophe vào value. DOCX/PNG/PPTX hiển thị nguyên chuỗi, không evaluate. |
| I-05 | seller_name = `("Công ty Mẫu Ánh Dương " * 700) + "HẾT-HÓA-ĐƠN"` | 15411 code points, NFC/whitespace hợp lệ. XLSX C2 lưu đủ; DOCX chia trang, PPTX chia slide và còn sentinel cuối. PNG đo thật: trả đầy đủ nếu <=10000 px, nếu vượt trả 422 EXPORT_TOO_LARGE; không crop để làm ca xanh. |
| I-06 | total_amount=-1 hoặc 9007199254740992; invoice_date=`2026-02-30`; currency=`USD`; invoice_number=null | Mỗi biến thể riêng không thể thành confirmed artifact hợp lệ; kiểm draft/final validators và route guards. Không render hoặc ghi event exported. Không sửa expected để cho phép export dữ liệu sai. |
| I-07 | Raw review seller_name=`  Công ty\nMẫu\tÁnh Dương  ` | Sau save/confirm, persisted value=`Công ty Mẫu Ánh Dương`; bốn renderer dùng đúng chuỗi này. Layout có thể wrap nhưng không tái tạo newline từ raw input. |
| I-08 | seller_name lần lượt theo E-01..E-09 bên dưới, mỗi input một lần xuất riêng | Cả bốn format dùng cùng E trên mọi chuỗi, kể cả không có control. Output và roundtrip theo bảng E; không collision giữa các request, không XML lỗi. JSON hiện hành giữ nguyên giá trị sau JSON parse. Thiếu glyph/font phải lỗi an toàn, không success event. |

Các công thức sinh chuỗi ở bảng dùng phép lặp chuỗi Python, không phải giá trị literal
đưa vào file. Giữ expected text đầy đủ trong test tương lai; sentinel kiểm phần cuối,
không thay so sánh toàn bộ chuỗi. Mốc EX-01 chỉ kiểm tính hợp lệ input, mapping và
expectations; roundtrip/visual/native thuộc các issue renderer và #140.

## Chuỗi xuất độc lập: escape, collision và roundtrip

Mỗi dòng E là **một input riêng** cho seller_name của I-BASE, rồi chạy riêng từng
format XLSX/DOCX/PNG/PPTX; lặp lại với request_content của A-BASE để kiểm cả hai mapping.
Riêng E-07 có whitespace U+0085 nên output trong bảng là oracle helper trước
normalization; qua service phải dùng E của giá trị đã normalize như giải thích dưới.
Không ghép các dòng thành một chuỗi mixed duy nhất. Cột input là **JSON string literal**:
JSON parse một lần để lấy input text, sau đó qua domain/confirm để lấy persisted text.
Cột output là **text logic thực** trong ô XLSX/bảng DOCX/slide PPTX hoặc vẽ trên PNG,
không phải JSON literal: mỗi dấu `\` trong inline code là một U+005C.

| Case | Nhóm | Input (JSON literal) | Output text E(s) |
| --- | --- | --- | --- |
| E-01 | control-only | `"A\u0001B"` | `A\u0001B` |
| E-02 | literal-escape-only | `"A\\u0001B"` | `A\\u0001B` |
| E-03 | mixed | `"A\u0001\\u0001\\B"` | `A\u0001\\u0001\\B` |
| E-04 | backslash-only, một ký tự | `"\\"` | `\\` |
| E-05 | backslash-only, hai ký tự | `"\\\\"` | `\\\\` |
| E-06 | literal escape khác và escape lạ | `"A\\u007F\\uFFFE\\qB"` | `A\\u007F\\uFFFE\\qB` |
| E-07 | control C0/C1 và scalar XML cấm (helper) | `"A\u007F\u0085\uFFFEB"` | `A\u007F\u0085\uFFFEB` |
| E-08 | Unicode thông thường, ngoài BMP | `"A😀ÁB"` | `A😀ÁB` |
| E-09 | literal giống escape riêng OOXML | `"A_x0001_B"` | `A_x0001_B` |

E-01/E-02 phải cho hai text khác nhau (8/9 ký tự); E-04/E-05 cho 2/4 backslash.
Với **mọi cặp input khác nhau**, output text phải khác nhau; D một lần phải thu lại
đúng input đã parse, gồm control và số backslash. Đặc biệt D(E-02) giữ literal
backslash + u0001, không biến thành control; không decode lặp tới khi hết escape.
E-07 kiểm tập escape cố định dù font có glyph; U+0085 là ca helper trực tiếp vì
domain whitespace normalization đổi nó thành space trước khi persisted: input service
của E-07 cho E(s)=`A\u007F \uFFFEB`, D thu lại A + U+007F + space + U+FFFE + B.
Tám dòng còn lại giữ nguyên text qua normalization domain. Các ca helper
không thay kiểm service/API persisted và không nới domain để ép input đi qua.

Khi triển khai: Office readback lấy text logic sau container decoding, xác minh
E-09 không bị writer/Office diễn giải thành control. Mở/save/readback Office vẫn
giữ E(s); sau nối fragment/loại break layout ghi nhận mới chạy D. PNG phải đo/vẽ
cùng expected text và visual review dấu/backslash; không tuyên bố PNG bytes có thể
giải mã thành text lossless bằng OCR. JSON export kiểm riêng: parse theo JSON hiện
hành trả s; không đòi bytes JSON serialization bằng cột E(s).

Biên mở rộng: input backslash lặp 16000 lần → 32000 backslash; U+0001 lặp 16000
lần → 96000 ký tự (`\u0001` lặp 16000). Helper không cắt ở 16000; XLSX phải fail
an toàn nếu text vượt budget 32767/giới hạn writer, không success event. DOCX/PPTX
chia trang/slide trên E(s), PNG preflight budget trên E(s), không truncate hoặc
chọn encoding khác để vừa. Thiếu glyph ngoài S cũng fail, không tự đổi sang escape.

Oracle Python dưới đây chỉ kiểm **thiết kế encoding**, không là renderer/helper
sản phẩm hoặc bằng chứng roundtrip Office/PNG. Có thể chạy block từ root repository;
nó đọc trực tiếp bảng expected để bắt nhầm số backslash, kiểm toàn bộ S và chuỗi
đến độ dài 5 trên alphabet chứa control/literal/backslash/Unicode.

```python
import itertools
import json
from pathlib import Path

S = set(range(0x20)) | set(range(0x7F, 0xA0)) | {0xFFFE, 0xFFFF}

def E(text):
    assert all(not 0xD800 <= ord(c) <= 0xDFFF for c in text)
    return "".join(
        "\\\\" if c == "\\" else f"\\u{ord(c):04X}" if ord(c) in S else c
        for c in text
    )

def D(text):
    result, i = [], 0
    while i < len(text):
        c = text[i]
        if c != "\\":
            assert ord(c) not in S and not 0xD800 <= ord(c) <= 0xDFFF
            result.append(c)
            i += 1
        elif text[i:i + 2] == "\\\\":
            result.append("\\")
            i += 2
        else:
            token = text[i:i + 6]
            assert len(token) == 6 and token[:2] == "\\u"
            assert all(c in "0123456789ABCDEF" for c in token[2:])
            scalar = int(token[2:], 16)
            assert scalar in S
            result.append(chr(scalar))
            i += 6
    return "".join(result)

source = Path("docs/testing/export-acceptance.md").read_text(encoding="utf-8")
rows = [line for line in source.splitlines() if line.startswith("| E-")]
assert len(rows) == 9
outputs = []
for row in rows:
    columns = [part.strip() for part in row.split("|")]
    original = json.loads(columns[3][1:-1])
    expected = columns[4][1:-1]
    assert E(original) == expected, columns[1]
    assert D(expected) == original, columns[1]
    outputs.append(expected)
assert len(set(outputs)) == len(outputs)

alphabet = ["A", "\\", "u", "0", "1", "\x01", "\x7F", "\x85", "\uFFFE", "Á"]
seen = set()
for length in range(6):
    for chars in itertools.product(alphabet, repeat=length):
        original = "".join(chars)
        encoded = E(original)
        assert D(encoded) == original and encoded not in seen
        seen.add(encoded)
for scalar in S:
    original = chr(scalar)
    assert E(original) == f"\\u{scalar:04X}" and D(E(original)) == original
for original, size in [("\\" * 16000, 32000), ("\x01" * 16000, 96000)]:
    assert len(E(original)) == size and D(E(original)) == original
for invalid in ["\\", "\\q", "\\u000", "\\u0041", "\\u007f", "\x01"]:
    try:
        D(invalid)
    except AssertionError:
        pass
    else:
        raise AssertionError(repr(invalid))
print(f"PASS: {len(rows)} expected rows; {len(seen)} distinct roundtrips; "
      f"{len(S)} escaped scalars; 2 expansion boundaries; 6 invalid encodings")
```

## Đơn đề nghị: input chuẩn A-BASE

```json
{
  "document_type": "don_de_nghi",
  "schema_version": "1.0.0",
  "document_id": "00000000000000000000000000000229",
  "run_id": "00000000000000000000000000001229",
  "revision": 3,
  "data": {
    "full_name": "Nguyễn Mẫu Ánh",
    "student_id": "0000123456",
    "date_of_birth": "2005-02-28",
    "class_name": "SE-MẪU-01",
    "faculty": "Công nghệ thông tin mẫu",
    "request_content": "Đề nghị cấp bản xác nhận phục vụ bài tập dữ liệu tổng hợp.",
    "request_date": "2026-12-09"
  },
  "review_status": "confirmed",
  "provenance": {
    "data_origin": "synthetic",
    "prediction_source": "model"
  },
  "exported_at": "2026-12-09T02:00:00Z"
}
```

Mỗi case sao chép A-BASE. Expected order: Họ và tên, Mã sinh viên, Ngày sinh, Lớp,
Khoa, Nội dung đề nghị, Ngày làm đơn. XLSX có A1:G2; không tạo cột/sheet hóa đơn.

| Case | Input / biến thể | Output mong đợi và cách kiểm khi triển khai |
| --- | --- | --- |
| A-01 | A-BASE | B2=`0000123456` text, C2/G2 là ISO text, toàn bộ A2:G2 là string. DOCX A4 đủ 7 nhãn; PNG width1600 và không mất dấu; PPTX metadata trước data, 16:9. Mọi metadata khớp revision3/run/document của A-BASE. |
| A-02 | request_content=`("Đề nghị xác nhận dữ liệu mẫu. " * 500) + "HẾT-ĐƠN"` | Chuỗi dài NFC <=16000; XLSX F2 lưu đủ, DOCX nhiều trang, PPTX nhiều slide với nhãn tiếp và sentinel cuối. PNG đo đầy đủ, thành công hoặc EXPORT_TOO_LARGE theo chiều cao thực; không cắt text. |
| A-03 | request_content=`("M" * 15992) + " HẾT-ĐƠN"` | Đúng 16000 code points, không whitespace đầu/cuối. Token dài phải wrap, còn sentinel, không overflow DOCX/PPTX. XLSX giữ đủ 16000, không truncate; PNG báo lỗi nếu H>10000. |
| A-04 | request_content lần lượt `=1+1`, `+SUM(A1:A2)`, `-1+2`, `@SUM(A1:A2)` | XLSX F2 string, không formula/external relationship; ba báo cáo văn bản literal. Nội dung không được diễn giải như HTML/OOXML. |
| A-05 | full_name input Unicode NFD của `Nguyễn Mẫu Ánh`; raw request_content có newline/tab/nhiều spaces | Sau review save/confirm, NFC và whitespace theo domain. Renderer không phục hồi raw/newline; dấu tiếng Việt và persisted text khớp ở cả bốn format. |
| A-06 | student_id=123456 (integer), student_id=`00A123`, date_of_birth=`2026-02-30`, request_date=`2000-01-01`, request_content=null | Mỗi biến thể riêng thất bại final validation/confirm. Không tạo artifact hoặc success event. ID không được tự ép từ integer thành string. |
| A-07 | Bản persisted revision3 confirmed; UI có text request_content mới chưa lưu | Export revision3 lấy **nội dung cũ đã lưu**; dirty form không chui vào file. Nếu UI đã save tạo revision4 draft thì yêu cầu revision3 bị REVISION_CONFLICT; revision4 bị NOT_CONFIRMED. |
| A-08 | Prediction request_content khác null; review `is_reviewed=true, reviewed_value=null` | Effective value=null, confirm/export bị chặn validation/NOT_CONFIRMED theo trạng thái persisted. Không fallback prediction để tạo báo cáo có vẻ hợp lệ. |

## Biên layout và kiểm liên định dạng

| Case | Setup | Expected |
| --- | --- | --- |
| B-01 | Layout PNG được đo H=9999,10000,10001; width1600 cố định | Hai giá trị đầu hợp lệ, H=10001 → HTTP422 EXPORT_TOO_LARGE, không ảnh một phần/event. Test unit layout bổ sung ca input persisted thực đo vượt pixel budget. |
| B-02 | Thiếu regular/bold font, hash font sai hoặc encoder phát sinh lỗi | Không fallback font, không HTTP200 file lỗi hoặc exported event. ErrorEnvelope an toàn, không path/stack; lỗi font/renderer nội bộ dùng INTERNAL_ERROR. |
| B-03 | Chạy I-BASE và A-BASE qua JSON + bốn format từ cùng revision | 5/7 trường cùng giá trị và metadata ngoại trừ exported_at riêng từng request. Xử lý timestamp timezone nhất quán, không ép timestamp các lần xuất độc lập phải bằng nhau. |
| B-04 | Word/PowerPoint/LibreOffice mở các case Unicode và long token | Không warning sửa file, không thiếu glyph/clipping/overflow; đủ trang/slide và sentinel; kiểm mọi trang/slide, ghi phiên bản công cụ/font. |
| B-05 | Gửi dữ liệu synthetic dưới provenance.data_origin=`sample` trong một artifact mẫu được phép | Các file hiện `sample` đúng artifact; không tự đổi thành `synthetic`. Đây là kiểm metadata, không cho phép đưa dữ liệu người dùng thật vào repo. |

Các case I-01..I-08, E-01..E-09, A-01..A-08, B-01..B-05 là mã ca kiểm thử EX-01,
không phải requirement IDs mới hoặc bằng chứng đã nghiệm thu #140.

## Điều kiện ghi nhận kết quả

Mỗi ca thực chạy phải ghi source HEAD/dirty state, case ID/input hash, format,
tool/font versions, output hash/dimensions/pages/slides hoặc HTTP error và request ID.
Không tự điền PASS cho các ca thiết kế; kiểm parser không thay visual review.
Các ca session/owner/stale/null và render-failure phải chạy qua service/API persisted
trên SQLite thật khi triển khai, không chỉ dựng artifact trực tiếp bỏ qua guard.
Giữ final web/AI gates của #85 riêng, không lấy bộ ca synthetic này thay nghiệm thu đó.
# XLSX invoice v2 — acceptance mở rộng #132

Owner chốt xuất toàn bộ header và bảng hàng theo
[mapping](../product/xlsx-invoice-v2.md). Invoice v1/đơn đề nghị giữ các ca bên dưới.
`test_export_xlsx_v2.py` kiểm roundtrip 21 header, 8 item fields, null/zero/empty,
leading zeros, exact decimal, monetary precision, encoding, UTF-16 boundary và
200 dòng dài. `test_export_xlsx_v2_api.py` kiểm persisted reviewed-null, JSON v2,
local/session/foreign owner, HTTP 422, render/encoder/receipt/transaction/lost-ACK
failures và concurrent row edits. [Excel thực tế](../reports/xlsx-invoice-v2-2026-12-19.md)
là evidence chức năng synthetic, không nghiệm thu OCR hoặc #140.

## PPTX — EX-10 / #138

`test_export_pptx.py` readback cover metadata/5/7/21fields/tám fields mỗi item,
null/empty/zero/exact decimal/order/mã trùng, E/control/combining/XML và long field
qua nhiều slides. Kiểm16:9/editable shapes/bounds/no external relationships/no
embedded images/fonts và serialization cleanup; short item không orphan amount.
`test_export_pptx_api.py` kiểm native binary contract/snapshot/readback và regression
JSON/XLSX/DOCX/PNG. Shared API matrices mở rộng PPTX cho local/session/foreign owner,
draft/invalid/stale/query guards, font/render/serialize/receipt faults/rollback/lost
ACK và concurrent save/reprocess với detached snapshot/receipt giữ revision cũ.

[HTTP/native33-slide render và visual evidence](../reports/pptx-export-138-2026-12-20.md)
ghi source/tool/font/sample IDs/hashes, actual counts và Windows limitations.
Synthetic inference/Google transport không được gọi là native OCR hoặc Google live;
PPTX editability kiểm riêng, không suy từ PDF/raster. Frontend selector thuộc139.

## PowerPoint trên web — EX-11 / #139

API/helper/component matrices thêm PPTX cho raw bytes/route/query/filename,
HTTP/network/auth errors, abort/session/no replay, dirty/invalid/unconfirmed/busy,
invoice v2 row locks, duplicate activation, diagnostics, cleanup và focus.
`pptx-export.spec.ts` dùng HTTP doubles kiểm keyboard/manual retry, desktop/mobile,
light/dark và late bytes sau session verification; không chứng minh renderer.

`pptx-download.ts` tải file thật qua UI/backend/SQLite rồi đọc bằng python-pptx:
16:9, ordered metadata/fields/items/null/zero/Unicode/IDs/decimal exact text và
receipt đúng persisted run/revision. Native invoice/application suites và synthetic
Google transport suite dùng cùng helper; application long-field giữ sentinel qua
continuation slides. JSON/XLSX/DOCX/PNG tiếp tục được tải/readback theo suites cũ.
[Evidence và giới hạn visual kế thừa](../reports/web-pptx-export-139-2026-12-20.md).
