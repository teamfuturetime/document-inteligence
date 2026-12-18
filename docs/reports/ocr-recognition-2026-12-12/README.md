# Pilot nhận dạng Tesseract PSM 4 và PSM 6 · #81

**Đề nghị review để chạy validation một lần với cặp cấu hình hiện tại.** Trên 90 tài liệu development synthetic, PSM 4 sửa đủ 5 lỗi đã định trước, giữ đúng mọi trường mà PSM 6 đọc đúng và tiếp tục bỏ trống các trường trống hoặc không đọc được. Chưa chốt candidate, chưa đổi cấu hình production. [Issue #81](https://github.com/teamfuturetime/document-inteligence/issues/81)

## Cách đo

Đã chạy tuần tự PSM 6 rồi PSM 4 theo [giao thức đã tích hợp](../../ml/ocr-experiments/issue81-recognition.md) từ cây Git sạch tại `16809b35a4c2f4cf5e5c36523fd6abd618172e05`. Dùng Tesseract 5.5.0.20241111, OEM 1, hai model `vie+eng` có hash khớp #79, scale 1,0 theo #80 và cùng rules, ngân sách xử lý, thứ tự và tập development. Hai cấu hình đã resolve chỉ khác PSM và mã phiên bản dùng để truy vết.

[Receipt JSON](../../evidence/ocr-recognition-2026-12-12/development.json) ghi run ID, cấu hình và hash, source, executable, model, rules, manifest, report/predictions và các ca thay đổi. Đã đối chiếu bytes ảnh/annotation, thứ tự 90 cặp, tính lại từng report từ prediction, kiểm ID token, liên kết evidence, hộp trên ảnh nguồn và ngân sách trên 180 lượt xử lý.

### Đối chiếu file gốc

Mỗi thư mục dưới đây chứa đúng hai file cần đối chiếu, `report.json` và `predictions.json`. Đường dẫn tính từ gốc checkout đã chạy pilot.

| Cấu hình | Thư mục output |
| --- | --- |
| PSM 6 (control) | `runtime/evaluation/issue81-20261212T103755691Z/psm6` |
| PSM 4 | `runtime/evaluation/issue81-20261212T103755691Z/psm4` |

Khi bàn giao cho reviewer, đóng gói đúng bốn file JSON synthetic, giữ cấu trúc hai thư mục và gửi qua kênh nội bộ đã được nhóm cho phép. Đối chiếu SHA-256 từng file với receipt trước khi dùng hàm `docintel.evaluation.product.evaluate` trên mỗi `predictions.json` để tính lại các chỉ số trong `report.json`. Archive, dữ liệu runtime, executable và model không đưa vào Git.

## Kết quả ghép cặp

| Chỉ số | PSM 6 | PSM 4 |
| --- | ---: | ---: |
| Trường đọc được đúng | 525/530 | 530/530 |
| Hóa đơn (45 mẫu) | 217/220 | 220/220 |
| Đơn đề nghị (45 mẫu) | 308/310 | 310/310 |
| Tài liệu đúng toàn bộ trường bắt buộc đọc được | 78/80 | 80/80 |
| Điền nhầm trường trống | 0/6 | 0/6 |
| Bỏ trống đúng ở vùng không đọc được | 4/4 | 4/4 |
| Trung vị thời gian pipeline mỗi mẫu | 1,215 s | 1,179 s |
| p95 theo nearest-rank, hạng 86 | 1,742 s | 1,485 s |
| Thời gian pipeline lớn nhất | 2,643 s | 2,116 s |
| Tổng thời gian chạy kể cả evaluator | 113,916 s | 109,842 s |

Tập đo có 10 tài liệu bị loại khỏi mẫu số document exact match vì có trường bắt buộc trống hoặc không đọc được. Cả hai lượt hoàn tất đủ 90 mẫu, không timeout, diện tích ảnh xử lý lớn nhất 1.860.000 pixels. Dùng cùng máy Windows 11 và CPU Intel Core i7-11850H, không kiểm soát cache OS và không đo RSS. Chênh lệch thời gian chỉ mô tả hai lượt này.

## Đối chiếu token và giá trị

- `hoa_don_012.seller_name` và `hoa_don_039.seller_name`: token `Lap` thành `Lập`; năm token giá trị vẫn cùng dòng trong từng arm.
- `hoa_don_039.total_amount`: token số `5.000.000` đúng ở cả hai arm. Cụm nhãn `Téng thanh toan:` thành `Tổng thanh toán:`, nên rule hiện có lấy được số tiền chuẩn `5000000` thay vì `null`.
- `don_de_nghi_002.faculty` và `don_de_nghi_059.faculty`: `Céng nghé théng tin` thành `Công nghệ thông tin`; nhãn `Khoa:` vẫn nhận được. Hai mẫu dùng chung layout.

Đây là toàn bộ năm thay đổi giá trị chuẩn hoá trong lượt đo. ID dòng/hộp trong receipt giúp đối chiếu từng arm với ảnh nguồn. Kết quả cho thấy thay PSM có tác động đến token quan sát được, chưa xác định được cơ chế nội bộ làm thay đổi dấu.

## Cổng validation

Điều kiện development đã đạt. Sau review, giữ nguyên source pipeline, hai config, rules, models và ngân sách, rồi dùng tập validation cố định để xác nhận lợi ích và kiểm lỗi phát sinh trước khi quyết định dùng PSM 4 hay giữ PSM 6. Chưa chạy validation hoặc test holdout. Không suy rộng kết quả development sang layout mới hoặc tài liệu người dùng. #82 tiếp nhận token và root cause sau khi #81 có quyết định được review.
