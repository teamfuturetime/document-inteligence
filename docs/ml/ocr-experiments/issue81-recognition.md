# Giao thức thử nghiệm chế độ nhận dạng Tesseract · #81

Bản chuẩn bị cho [#81](https://github.com/teamfuturetime/document-inteligence/issues/81). Nhóm đã [nghiệm thu #79](https://github.com/teamfuturetime/document-inteligence/issues/79#issuecomment-7516500337) và [chốt #80 giữ scale 1,0](https://github.com/teamfuturetime/document-inteligence/issues/80#issuecomment-7516502127). [PR #93](https://github.com/teamfuturetime/document-inteligence/pull/93) theo dõi việc tích hợp bằng chứng của #80. Cặp cấu hình dưới đây áp dụng cho quyết định giữ scale 1,0.

## Giả thuyết và đối chứng

[Phân tích #79](../../reports/ocr-triage-2026-12-03/README.md) ghi nhận bốn lỗi dấu trong token giá trị và một lỗi token nhãn khiến phép so literal bỏ qua tổng tiền dù token số đúng. So PSM 4 (chế độ giả định một cột) với PSM 6 (một khối) để kiểm tra liệu cách chia vùng và dòng có khôi phục được nhãn hoặc giá trị ở hai layout gặp lỗi. Các ca này chưa xác định được nguyên nhân mất dấu bên trong Tesseract.

- Dùng đúng một cặp cấu hình. Control là `PipelineConfig()` tại source đã chốt; biến thể chỉ khác PSM và mã phiên bản phục vụ truy vết. Giữ scale 1,0, rotation, autocontrast, ngưỡng trường 0,5, OEM 1, `vie+eng`, engine và model đã pin, cùng rules và ngân sách bytes, pixels và deadline.
- Chạy native trên cùng 90 tài liệu synthetic thuộc development, cùng thứ tự và môi trường. Kiểm hash manifest, ảnh và annotation, cùng membership trước khi so. Gold chỉ được evaluator đọc sau khi nhận prediction. Dùng thư mục mới dưới `runtime/` cho mỗi lượt.
- Theo dõi riêng `hoa_don_012.seller_name`, `hoa_don_039.seller_name`, `hoa_don_039.total_amount` và `faculty` trên `don_de_nghi_002` và `don_de_nghi_059`. Giữ các đối chứng của #79 về số hóa đơn có 0 đầu, số tiền integer, ngày sai lịch, trường trống và mã sinh viên bị che. Hai ca faculty cùng layout.

## So sánh và quyết định

1. Từ hai prediction trước review, ghép cặp theo sample/field. Báo số sửa đúng và số lỗi phát sinh, support và độ chính xác theo field/document type, tỷ lệ điền nhầm trường trống và tỷ lệ abstain ở vùng không đọc được. Với các ca thay đổi, đối chiếu chuỗi token, dòng, token ID và hộp về frame nguồn; phân biệt token được sửa, thay đổi phép gán và dạng giá trị sau normalize.
2. Đối chiếu lỗi OCR/deadline, kích thước ảnh giải mã và giới hạn pixels. Tính latency riêng cho mỗi arm từ `prediction.metadata.elapsed_seconds` của từng mẫu trong `predictions.json`. Đây là thời gian pipeline theo đồng hồ monotonic, tính bằng giây. Với `N` mẫu hợp lệ, sắp xếp tăng dần, tính trung vị theo quy ước thông thường (trung bình hai giá trị giữa nếu `N` chẵn), lấy p95 tại hạng `ceil(0,95 × N)` đếm từ 1, và max là giá trị cuối. Với đủ 90 mẫu, p95 là hạng 86. Nếu arm lỗi hoặc thiếu mẫu, ghi nguyên nhân và số mẫu có số đo, không đối chiếu percentile như thể cả hai arm đã chạy đủ. Ghi CPU/OS, thứ tự chạy và điều kiện cache quan sát được. Nếu đo wall time toàn lượt, báo riêng.
3. Đề xuất dừng PSM 4 nếu không khôi phục ca mục tiêu hoặc nếu phát sinh lỗi ở field đang đúng, điền nhầm trường trống/vùng che, sai frame, hoặc lỗi/vượt giới hạn tài nguyên. Ngưỡng latency ngoài deadline hiện hành cần owner chốt trước khi dùng làm tiêu chí nghiệm thu. Nếu development có tín hiệu và qua các điều kiện này, khóa cặp cấu hình rồi xin review để chạy validation một lần theo [#76](https://github.com/teamfuturetime/document-inteligence/issues/76). Giữ control nếu validation không xác nhận lợi ích. Không dùng split test để lựa chọn.

Biên bản mỗi arm cần ghi run ID, source commit, hash bytes file cấu hình nếu dùng, hash cấu hình đã resolve, engine/executable, revisions và hashes model, hash rules và dự đoán, dataset/manifest và giới hạn của phép đo. Mỗi thay đổi cần bằng chứng token/field và đường dẫn tái lập. Dữ liệu synthetic dùng lại layout giữa các split. Kết quả không đại diện cho tài liệu thực hoặc layout chưa gặp.

Giai đoạn chuẩn bị chỉ gồm giao thức và cấu hình ngoài production. Đổi mặc định nếu được nhóm chấp nhận sau validation sẽ cần version/hash/evidence và regression native hóa đơn, đơn đề nghị và PDF, gồm TSV, geometry và ca lỗi. Bàn giao các ca còn lại cho #82 sau khi #81 được chốt.

## Chạy development sau khi điều kiện được đáp ứng

Từ thư mục gốc repo tại một commit sạch đã thống nhất, chuẩn bị Tesseract và traineddata theo README. Nếu máy có nhiều bản Tesseract, đặt `DOCINTEL_TESSERACT_EXECUTABLE` trong phiên PowerShell thành đường dẫn bản đã dùng cho baseline. Bước kiểm tra bên dưới lấy engine và model qua cùng `Settings` mà evaluator dùng, so với receipt #79 và in thêm hash executable cho biên bản chạy. Lưu kết quả kiểm cùng biên bản local trước khi chạy hai arm.

Arm PSM 6 dùng mặc định; arm PSM 4 dùng [cấu hình riêng](issue81-psm4.json). Chạy tuần tự và dừng nếu một lệnh trả lỗi.

```powershell
@'
from hashlib import file_digest
import json
from pathlib import Path
from shutil import which

from docintel.config import ROOT, Settings
from document_pipeline.tesseract import probe

settings = Settings()
receipt = ROOT / "docs/evidence/ocr-triage-2026-12-03/development.json"
expected = json.loads(receipt.read_text(encoding="utf-8"))["provenance"]
actual = probe(settings.tesseract_executable, settings.tessdata_dir)
for key in ("engine_version", "model_revision", "model_sha256"):
    if actual[key] != expected[key]:
        raise SystemExit(f"Baseline mismatch for {key}: {actual[key]} != {expected[key]}")
executable = Path(which(settings.tesseract_executable) or settings.tesseract_executable)
with executable.open("rb") as stream:
    actual["executable_sha256"] = file_digest(stream, "sha256").hexdigest()
print(json.dumps(actual, sort_keys=True))
'@ | uv run --project backend --locked python -
if ($LASTEXITCODE -ne 0) { throw 'OCR baseline preflight failed' }

$trial = [DateTime]::UtcNow.ToString('yyyyMMddTHHmmssfffZ')
uv run --project backend --locked python scripts/evaluate_model.py --split development --output "runtime/issue81-$trial-psm6"
if ($LASTEXITCODE -ne 0) { throw 'PSM 6 run failed' }
uv run --project backend --locked python scripts/evaluate_model.py --split development --config docs/ml/ocr-experiments/issue81-psm4.json --output "runtime/issue81-$trial-psm4"
if ($LASTEXITCODE -ne 0) { throw 'PSM 4 run failed' }
```

Hash SHA-256 của cấu hình chuẩn bị, trước khi chạy:

| Dữ liệu | SHA-256 |
|---|---|
| File PSM 4 theo Git blob LF | `a760eedde3245b2b8d44717e247d11bba2c13bbcaa93ac5cbd209cf4b7247e96` |
| Cấu hình đã resolve PSM 6 | `3615bd047d1f1e3897482040368f991002d12cfc9bc2e8a9591e871308d1b5ff` |
| Cấu hình đã resolve PSM 4 | `4f25c524cabd825c9486c992dc7f1a5b79716e4fdd1515ecc83342621893739e` |

Trước phép đo, ghi thêm SHA-256 của file PSM 4 thực tế bằng `Get-FileHash` và lưu đầu ra với biên bản local để đối chiếu cả bytes lẫn hash cấu hình đã resolve.

## Kiểm chứng biên bản sau phép đo

Giải nén bốn JSON synthetic đã nhận từ người chạy vào thư mục có hai mục con `psm6/` và `psm4/`. Mỗi mục chứa `report.json` và `predictions.json` nguyên gốc. Từ checkout có manifest cùng phiên bản, truyền đường dẫn biên bản và thư mục vừa giải nén:

```powershell
uv run --project backend --locked python scripts/verify_ocr_pilot_receipt.py $receiptPath $outputRoot
```

Công cụ ràng buộc từng bản ghi với đúng split, loại tài liệu, hash ảnh và annotation trong manifest. Sau đó công cụ đối chiếu hash của bốn JSON, kiểm provenance, tính lại chỉ số theo trường và loại tài liệu, latency và các thay đổi giữa hai cấu hình. Lệnh chỉ đọc file và trả mã lỗi khác 0 khi có sai lệch. Gold chỉ dùng cho kiểm chứng offline. Kiểm tra này không chạy OCR hoặc thay cho quyết định nghiệm thu.
