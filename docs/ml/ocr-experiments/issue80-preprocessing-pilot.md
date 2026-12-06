# #80 — Phép thử scale 1,25 trên OCR development

Phạm vi chuẩn bị theo [#80](https://github.com/teamfuturetime/document-inteligence/issues/80), với [triage #79 tại PR #92](https://github.com/teamfuturetime/document-inteligence/pull/92). #76 và #78 đã tích hợp. #79 còn chờ nghiệm thu. Pilot chỉ dùng development synthetic để nhóm review giả thuyết. Quyết định chọn cấu hình và validation chờ các điều kiện của issue. #81 dùng quyết định #80 sau review.

## Giả thuyết và đối chứng

Ở hóa đơn layout 0 và đơn đề nghị layout 2, OCR đọc sai dấu trong vùng chữ nhìn rõ. Một lần tăng scale từ 1,0 lên 1,25 có thể giúp giữ nét dấu hoặc đọc đúng nhãn tổng tiền. Dùng mặc định làm đối chứng và một [cấu hình pilot](issue80-scale-125.json). Chỉ đổi scale và trường version để truy vết. Giữ PSM6, OEM1, vie+eng, hash model, rotation 0, autocontrast tắt, threshold 0,5, rules, source và các giới hạn pipeline.

Chọn trước toàn bộ 90 mẫu development của manifest product-synthetic-1.0.0 (45 hóa đơn và 45 đơn đề nghị). Phân tích riêng năm trường nghi ngờ ở hoa_don_012, hoa_don_039, don_de_nghi_002 và don_de_nghi_059. Đối chứng cùng layout gồm hoa_don_012.invoice_number giữ số 0 đầu và hoa_don_012.total_amount giữ kiểu integer. Hai ca absent hoa_don_003.seller_name, don_de_nghi_003.student_id và hai vùng che don_de_nghi_002/059.student_id phải giữ null. Đối chứng lịch hoa_don_004.invoice_date giữ đúng giá trị nhìn thấy, kể cả khi không hợp lệ.

## Lệnh pilot

Từ checkout sạch, dùng cùng Tesseract 5.5.0.20241111 và thư mục model đã kiểm hash như [baseline #78](https://github.com/teamfuturetime/document-inteligence/pull/91). Lệnh dùng model native và tạo thư mục kết quả riêng chưa tồn tại:

~~~powershell
uv run --project backend --locked python scripts/check_data.py
uv run --project backend --locked python scripts/evaluate_model.py --split development --output runtime/evaluation/issue80-development-control-001
uv run --project backend --locked python scripts/evaluate_model.py --split development --config docs/ml/ocr-experiments/issue80-scale-125.json --output runtime/evaluation/issue80-development-scale125-001
~~~

Chạy control trước pilot trên cùng máy. Ghi source/dirty state, hardware/runtime, executable/model/config/manifest/rules hashes, run IDs và hashes report/predictions. Ghép cùng sample ID, bytes ảnh, gold, document type và support. Ghi thay đổi từng trường, đủ hai schema, field mới sai/mất, absent extra-fill, unreadable non-null, document exclusions và token tham chiếu bằng chứng. Kiểm token box trong frame nguồn, giới hạn pixel sau resize và thời gian pipeline, ghi p95/max và bất kỳ lỗi timeout. Kích thước raster dùng để theo dõi budget ảnh, không thay số đo RSS. Giữ raw outputs ngoài Git.

## Tiêu chí trước khi xem kết quả

Pilot chỉ đủ lý do đề nghị chạy validation nếu sửa ít nhất một trong năm trường mục tiêu, giữ mọi trường đang đúng ở development, giữ abstention absent/unreadable, giữ evidence trong frame nguồn và không vượt pixel/deadline. Một lỗi mới ở trường khác cũng được ghi rõ dù số đúng tổng thể tăng. Nếu pilot không đạt, đề xuất giữ scale 1,0 và ghi phép thử bị loại, chờ review trước khi nối #81. Chi phí đo từ hai lượt chạy nối tiếp để mô tả, không kết luận thống kê hoặc SLA.

Nếu pilot đạt thì lặp đúng hai cấu hình trên validation cố định sau khi nhóm duyệt phụ thuộc. Giữ đủ mọi trường đang đúng, bảo toàn absent/unreadable, provenance, geometry và resource budgets. Kiểm native invoice/application/PDF và các suite preprocessing trước khi đề xuất đổi mặc định. Không dùng test holdout, không thêm biến thử sau khi đọc validation, không gọi đây là ngưỡng chất lượng sản phẩm. Xem [protocol hiện hành](../evaluation-protocol.md) và [#76](https://github.com/teamfuturetime/document-inteligence/issues/76).
