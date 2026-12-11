# #80 — Kết quả thử scale 1,25 trên development

**Đề xuất giữ scale 1,0 và loại scale 1,25 ở vòng development.** Phóng ảnh sửa 5 trường mục tiêu và làm sai 16 trường vốn đúng của đơn đề nghị. Kết quả vi phạm tiêu chí đã ghi ở [protocol pilot](../../ml/ocr-experiments/issue80-preprocessing-pilot.md) trước khi đo.

## Kết quả ghép cặp

| Chỉ số | Đối chứng 1,0 | Pilot 1,25 |
| --- | ---: | ---: |
| Tổng số trường đọc được đúng | 525/530 | 514/530 |
| Hóa đơn | 217/220 | 220/220 |
| Đơn đề nghị | 308/310 | 294/310 |
| Tài liệu đúng hết trên tập đủ trường đọc được | 78/80 | 66/80 |
| Điền thêm ở trường absent | 0/6 | 0/6 |
| Giữ null ở trường unreadable | 4/4 | 4/4 |
| Thời gian toàn lệnh | 66,38 giây | 70,42 giây |
| Trung bình / p95 / max mỗi tài liệu | 0,729 / 0,826 / 0,921 giây | 0,775 / 0,876 / 0,958 giây |
| Pixel frame xử lý lớn nhất | 1.860.000 | 2.907.000 |

Cả hai lượt có 10 tài liệu bị loại khỏi document exact-match do trường bắt buộc absent/unreadable. Tất cả 90 tài liệu ở mỗi lượt hoàn tất trong budget ảnh 16 triệu pixel và deadline 30 giây. Đã kiểm box và ID evidence của 4.551 token đối chứng và 4.564 token pilot trong frame nguồn chuẩn hóa EXIF. Mỗi trường non-null trỏ về token tồn tại. Đây là phép kiểm tính nhất quán hình học của dữ liệu, chưa phải đối chiếu độc lập giao diện preview. Thời gian tính p95 bằng nearest rank, hai lượt chạy nối tiếp nên có thể bị ảnh hưởng bởi cache. Chưa đo RSS. Pixel là lượng dữ liệu raster, không dùng thay số đo bộ nhớ.

### Các trường thay đổi

- Hai tên đơn vị bán hàng ở hoa_don_012 và hoa_don_039 đọc được “Lập” thay cho “Lap”. Nhãn tổng thanh toán của hoa_don_039 đọc đúng để trả integer 5000000.
- Hai trường faculty trong don_de_nghi_002 và don_de_nghi_059 đọc đúng “Công nghệ thông tin”. Hai vùng mã sinh viên bị che trong cùng mẫu vẫn trả null.
- Phát sinh **14 lỗi full_name và 2 lỗi request_content**. Ví dụ don_de_nghi_023 đọc “Nguyễn” thành “Nguyén”, còn don_de_nghi_057 mất dấu trong “đang theo học”. Phiên bản mặc định đọc đúng cả hai trường ở hai mẫu này.
- Kiểm soát số 0 đầu, integer, trường trống và ngày sai lịch theo protocol cho kết quả như đối chứng. Danh sách 21 trường thay đổi, số đúng/sai theo field/schema, token IDs, box ở ca mục tiêu và run hashes có trong [JSON evidence](../../evidence/ocr-preprocessing-2026-12-03/development.json).

## Truy vết file cấu hình

Hash file pilot trong lượt chạy ngày 03/12 là `c5f96e82ad3ca0f9197c82614d2704a808ad987323d066fcc8ec817aa0c11423`. Đã đối chiếu với file gốc còn trên máy tác giả. File là UTF-8 không BOM, các dòng bên trong kết thúc bằng LF, riêng newline cuối là CRLF. Git chuẩn hóa newline cuối thành LF theo thuộc tính eol=lf. Hash byte của blob tại commit đo là `cb825790d793c25ec7b486bcfcf6ab7bb03f6fa867fcf199323e98b3051dfbbf`.

Để tái tạo đúng bytes của file lúc đo, đọc blob nguyên byte từ commit e2d3441 rồi thay **chỉ byte LF cuối** bằng CRLF. Hai file parse thành cùng JSON và giữ cùng hash cấu hình sau khi khai triển mặc định. Hash file lịch sử, ID lượt chạy và hash kết quả được giữ nguyên. Chi tiết hai lớp hash nằm trong [JSON evidence](../../evidence/ocr-preprocessing-2026-12-03/development.json).

## Tái lập và giới hạn

Hai lượt thực thi trên cùng checkout sạch e2d3441475518c0db2fbf368d7d011e570b8ce0d, Windows AMD64/CPU, Python 3.14.5, Pillow 12.3.0 và Tesseract 5.5.0.20241111, cùng vie/eng đã pin. Đối chứng fa735bc9e14a4b37a90bead21c1f8ef6, pilot 140eeabe96d449a78b8cfca6a3a1bbd5. Dùng hai lệnh đã công bố trong protocol. Đã kiểm cùng source, model, rules, manifest, input và gold ở cả hai phía. Cấu hình chỉ khác scale và version. Tính lại metrics từ raw predictions bằng evaluator hiện hành và đối chiếu per-field, present/absent/unreadable, exclusions và thay đổi từng mẫu. Raw reports/predictions được giữ ngoài Git. Kết quả được chuẩn bị qua Quang với Codex hỗ trợ.

Đối chứng khớp số đúng theo loại tài liệu trong baseline #78. Hai lượt là 180 lần xử lý trên 90 tài liệu synthetic, template còn lặp giữa splits. Pilot đã bị loại ở development, vì vậy lượt này dừng trước validation và test holdout. Phép thử không đổi mặc định, rules, model, schema, gold hoặc split. Suite pipeline 32 tests, Ruff check/format, data và 29 contracts đạt. Chờ review [#80](https://github.com/teamfuturetime/document-inteligence/issues/80) và nghiệm thu #79 để xác nhận phương án giữ scale 1,0 trước #81. Không dùng pilot làm candidate đã chốt.
