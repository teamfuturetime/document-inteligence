# Phân tích lỗi OCR trên development · #79

Nguồn là [PR #91 tại cc6aba0](https://github.com/teamfuturetime/document-inteligence/pull/91/commits/cc6aba012b748d07eff9c90595535eedce85e5bc), [development evidence](https://github.com/teamfuturetime/document-inteligence/blob/cc6aba012b748d07eff9c90595535eedce85e5bc/docs/evidence/ocr-baseline-2026-12-02/development.json), run default `68288a0251ac40fb9cf00367efc7f81f`. [JSON triage](../../evidence/ocr-triage-2026-12-03/development.json) ghi hash đầu vào, hash annotation, run, config, model, rule, token IDs và tọa độ từng ca.

## Tình trạng đầu vào

Tiêu chí [#76/PR #90](https://github.com/teamfuturetime/document-inteligence/pull/90) và baseline [#78/PR #91](https://github.com/teamfuturetime/document-inteligence/pull/91) đã tích hợp vào main. Packet này giữ liên kết và hash của run gốc. Evidence development ở bản baseline đã tích hợp được kiểm byte với artifact gốc trước khi bàn giao. Tuấn đã [đối chiếu độc lập](https://github.com/teamfuturetime/document-inteligence/pull/92#pullrequestreview-6174536156) trước vòng review cuối trên bản đồng bộ.

## Phương pháp

Codex xem crop từ bốn ảnh synthetic gốc chứa năm lỗi. Việc đối chiếu dùng token và tọa độ trên ảnh đã chuẩn hóa EXIF, gốc trên trái, kích thước 1200 × 1550. Kiểm SHA-256 của bốn artifact bàn giao cùng membership và bytes ảnh/annotation trên 120 mẫu development/validation. Phân loại lỗi và chọn ca thử chỉ dùng development.

Chạy lại hàm trích xuất trên token đã lưu cho chín tài liệu development, với ngưỡng điểm 0,5 và source pipeline của baseline. Kết quả fields khớp cả chín tài liệu. Kiểm từng token ID, bounds và tham chiếu evidence. Ca đối chứng tổng tiền chỉ đổi một token trong bộ nhớ để xác định cơ chế, không đưa token chỉnh tay vào bộ kết quả OCR. Đây là đối chiếu do Codex hỗ trợ, không phải xác nhận QA bằng mắt của thành viên.

## Năm lỗi đã phân loại

| Mẫu và trường | Ảnh nguồn và dự đoán | Token quan sát và nguyên nhân |
|---|---|---|
| `hoa_don_012.seller_name` | Ảnh ghi “Công ty Giả Lập 112”, raw/normalized ghi “Công ty Giả Lap 112”. | `p0-w27`, box [240, 526, 285, 552], là “Lap”. Nhãn đã khớp, token giá trị thiếu dấu. |
| `hoa_don_039.seller_name` | Ảnh ghi “Công ty Giả Lập 139”, raw/normalized ghi “Công ty Giả Lap 139”. | `p0-w27`, cùng vùng nguồn, là “Lap”. Ảnh còn dấu, lỗi xuất hiện trước normalization. |
| `hoa_don_039.total_amount` | Ảnh ghi “Tổng thanh toán: 5.000.000”. Giá trị chuẩn là integer 5000000. Trích xuất trả `null`, `NO_SUPPORTED_EVIDENCE`, 0 ứng viên. | `p0-w29..32` đọc “Téng thanh toan: 5.000.000” ở hai dòng đúng vùng nguồn. Fold nhãn thành “teng thanh toan”, lệch alias “tong thanh toan”. Số tiền vẫn đúng trong token, nhưng bộ so nhãn không tạo ứng viên. |
| `don_de_nghi_002.faculty` | Ảnh ghi “Công nghệ thông tin”, raw/normalized ghi “Céng nghé théng tin”. | Nhãn `p0-w28` đọc đúng “Khoa:”. `p0-w29..32` chứa chữ sai dấu. Mapping đã lấy đúng vùng. |
| `don_de_nghi_059.faculty` | Ảnh ghi “Công nghệ thông tin”, raw/normalized ghi “Céng nghé théng tin”. | Cùng lỗi token và cùng tọa độ như mẫu 002. Hai mẫu cùng `layout_2`, nên không tính là hai dạng lỗi độc lập. |

**Ca tổng tiền.** Thay riêng `p0-w29` từ “Téng” thành “Tổng” trong phép thử chẩn đoán và giữ nguyên token còn lại, tọa độ và điểm. Bộ trích xuất trả integer 5000000. Điều này xác định điểm vướng tại nhãn OCR và phép so literal hiện có. Không thấy bằng chứng thiếu token số, sai geometry hoặc điểm dưới ngưỡng trong ca này. Suy ra số tiền từ vị trí đơn thuần hoặc thêm alias cho chữ lỗi cụ thể có thể tạo nhầm trường trong tài liệu khác.

**Ảnh hưởng khi review.** Bốn trường chữ có evidence hợp lệ nhưng giá trị sai dấu vẫn cần đối chiếu ảnh. Giá trị thiếu tổng tiền hiện là `null` và cần người dùng bổ sung. Validation theo kiểu/required và điểm heuristic không xác minh chữ đúng dấu. Không có bằng chứng đủ để xác định nội bộ Tesseract mất dấu do mô hình, raster hay cách chia vùng.

## Support và đối chứng

| Nhóm development | Đúng/trường đọc được | Trống/vùng che | Lỗi |
|---|---:|---:|---|
| 45 hóa đơn | 217/220 | 3/2 | 2 seller_name sai, 1 total_amount thiếu |
| 45 đơn đề nghị | 308/310 | 3/2 | 2 faculty sai |
| Tổng | 525/530 | 6/4 | 4 giá trị sai dấu trong token, 1 nhãn OCR làm mapping trả null |

`seller_name` đúng 38/40 present, `total_amount` 44/45, `faculty` 43/45. Hai lỗi seller và ca tổng tiền nằm ở hóa đơn `layout_0`; lỗi faculty ở hai đơn `layout_2`, nơi trường mã sinh viên bị che. Vùng `faculty` vẫn nhìn rõ và nằm ngoài vùng che.

- Trên ca `hoa_don_012`, trường đúng `invoice_number = "0041012"` giữ các số 0 đầu, `total_amount = 1625000` giữ kiểu integer và đủ evidence. Dùng làm đối chứng cùng layout.
- `hoa_don_003.seller_name` và `don_de_nghi_003.student_id` trống và vẫn `null` ở cả chế độ mặc định lẫn đối chứng bỏ ngưỡng.
- `don_de_nghi_002/059.student_id` bị che. Token “ee” có điểm khoảng 0,297. Mặc định trả `null`, còn đối chứng ngưỡng 0 trả “ee”. Giữ các ca này để bắt lỗi điền dữ liệu không đọc được.
- `hoa_don_004.invoice_date` giữ nguyên “31/02/2026” nhìn thấy trên ảnh, để validation báo sai lịch. Một ngày hợp lệ như `don_de_nghi_004.date_of_birth` vẫn chuẩn hóa ISO.

## Bàn giao thí nghiệm

1. **[#80](https://github.com/teamfuturetime/document-inteligence/issues/80).** Thử đúng một kích cỡ `scale=1.25` đối chiếu `scale=1.0` sau khi các phụ thuộc được nghiệm thu. Giả thuyết là phóng nhẹ nét dấu có thể giúp ở hai layout quan sát. Giữ PSM6, ngôn ngữ, model, rotation, autocontrast, quy tắc mapping và ngưỡng. Trước validation, dùng bốn ảnh lỗi và đối chứng từ development để kiểm giá trị, token, vùng nguồn và budget. Nếu có tín hiệu, xác nhận trên dev/validation cố định với per-field support, absent/unreadable, thời gian, pixel và lỗi deadline. Giữ mặc định nếu thêm lỗi trường đúng, trả giá trị từ vùng che, sai frame, vượt budget hoặc không thấy lợi ích được xác nhận. Không đề xuất deskew, denoise hay đổi ngưỡng từ dữ liệu hiện có.
2. **[#81](https://github.com/teamfuturetime/document-inteligence/issues/81).** Chỉ sau quyết định #80, giữ nguyên preprocessing đã chốt và đối chiếu PSM6 với một mode phù hợp bố cục một cột, dự kiến PSM4. Giả thuyết là chia khối có thể ảnh hưởng nhãn và dòng giá trị, chưa có bằng chứng đó là nguyên nhân chính của lỗi dấu. Kiểm token và phân dòng cùng các điều kiện giữ/reject ở trên. Bỏ thí nghiệm nếu đối chứng development không ủng hộ giả thuyết. Ghi lựa chọn cuối hoặc giữ mặc định, cấu hình/hash, phiên bản engine/model, latency và các ca đã chạy.
3. **[#82](https://github.com/teamfuturetime/document-inteligence/issues/82).** Với các lỗi còn tái hiện trên OCR đã chốt, bàn giao source, token IDs, frame, nguyên nhân và ca đúng/absent/unreadable để làm regression. Chỉ xem xét sửa mapping khi token thực sự còn đủ bằng chứng. Không suy chữ hoặc khu vực đã che.

Khi bàn giao, [pilot #80](https://github.com/teamfuturetime/document-inteligence/pull/93) đã đo trên development: scale 1,25 sửa năm lỗi mục tiêu và gây 16 lỗi mới. #80 đề xuất giữ 1,0 để nhóm review. #81 vẫn chờ quyết định này. Giữ nguyên dữ liệu, rule, schema và production defaults. Không dùng holdout để chọn biến thử. Dữ liệu dùng layout synthetic lặp, nên kết luận giới hạn ở ca đã đo. Ngưỡng chất lượng sản phẩm và quyết định nghiệm thu thuộc [#76](https://github.com/teamfuturetime/document-inteligence/issues/76).
