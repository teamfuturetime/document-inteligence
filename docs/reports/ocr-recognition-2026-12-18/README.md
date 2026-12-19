# Validation nhận dạng Tesseract PSM 4 và PSM 6 · #81

Kết quả validation ủng hộ đề xuất chọn PSM 4. Quyết định khóa candidate và đổi mặc định cần review riêng của nhóm theo [giao thức #81](../../ml/ocr-experiments/issue81-recognition.md).

## Phương pháp

Chạy một cặp cố định PSM 6 rồi PSM 4 trên 30 tài liệu validation của `product-synthetic-1.0.0`, tách riêng khỏi 90 tài liệu development. Source sạch `bb0f91e0170723a939c294e15637fb4946c5aed0`. Các thành phần pipeline, evaluator, cấu hình và manifest giữ nguyên so với pilot development; dùng Tesseract 5.5.0.20241111, model vie+eng cùng hash, scale 1,0 và ngân sách 30 giây/16 triệu pixels. Hai config resolve chỉ khác PSM và version. Phép đo do Quang thực hiện theo yêu cầu hiện tại, chờ nhóm review quyết định candidate.

## Kết quả

| Chỉ số | PSM 6 | PSM 4 |
| --- | ---: | ---: |
| Trường đọc được đúng | 174/176 (98,86%) | 176/176 (100%) |
| Hóa đơn (trường đọc được) | 71/73 | 73/73 |
| Đơn đề nghị (trường đọc được) | 103/103 | 103/103 |
| Tài liệu đúng toàn bộ trường bắt buộc đọc được | 25/26 | 26/26 |
| Điền nhầm trường trống | 0/2 | 0/2 |
| Bỏ trống đúng vùng không đọc được | 2/2 | 2/2 |
| Trung vị (giây) | 0,7483 | 0,85235 |
| p95 nearest-rank (giây, hạng 29) | 0,9631 | 1,2061 |
| Max (giây) | 1,0937 | 1,2843 |
| Wall time (giây) | 24,4124 | 27,7577 |
| Timeout | 0 | 0 |

Bốn tài liệu bị loại khỏi mẫu số document exact match vì trường bắt buộc trống hoặc không đọc được. Hai thay đổi duy nhất: `hoa_don_021.total_amount` từ null thành 2750000 và `hoa_don_066.seller_name` từ “Công ty Giả Lap 166” thành “Công ty Giả Lập 166”. Cả hai đều khớp annotation. Không có hồi quy trường present hoặc điền mới trường absent/unreadable. Cả 60 lượt đáp ứng giới hạn, tối đa 1.860.000 pixels. Đã kiểm frame nguồn, bounds token và liên kết evidence trên cả hai arm.

PSM 4 tăng p95 khoảng 25,2% trên hai lượt chạy nối tiếp này; cache OS không được kiểm soát và RSS không được đo. Đây là kết quả mô tả trên dữ liệu synthetic; cần owner đánh giá trade-off latency nếu chọn candidate.

## Evidence và bàn giao

[Receipt validation](../../evidence/ocr-recognition-2026-12-18/validation.json) ghi hai run ID, hashes source/config/model/manifest/report/predictions, số liệu và toàn bộ field thay đổi. Các file gốc nằm dưới `runtime/evaluation/issue81-validation-20261218T143513928Z/` với hai thư mục `psm6/` và `psm4/`, mỗi thư mục chứa `report.json` và `predictions.json`. Có thể bàn giao bốn file synthetic qua kênh nội bộ được phép. Kiểm lại cặp artifact bằng lệnh:

```powershell
uv run --project backend --locked python scripts/verify_ocr_pilot_receipt.py docs/evidence/ocr-recognition-2026-12-18/validation.json runtime/evaluation/issue81-validation-20261218T143513928Z
```

Verifier đã pass 30 cặp; report được tính lại từ predictions. [Development evidence](../ocr-recognition-2026-12-12/README.md) cung cấp kết quả 90 mẫu trước đó. Không thêm biến thử sau validation. Chưa chạy test holdout, khóa candidate hoặc thay production default. Sau review quyết định, phối hợp native regression invoice/application/PDF và bàn giao lỗi liên quan cho #82 theo protocol.
