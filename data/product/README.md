# Dataset sản phẩm synthetic 1.0.0

150 parent documents tự thiết kế: 75 hóa đơn header/totals và 75 đơn đề nghị đánh máy. Manifest ở [product.json](../manifests/product.json), tổng 90 development, 30 validation và 30 test. Ba layout mỗi loại; cùng template có thể xuất hiện giữa các splits, không phải phép đo bố cục chưa thấy. Không có hồ sơ thật hoặc danh tính người tham gia thật.

Generator `scripts/generate_product_dataset.py` tạo labels, render từng dòng và kiểm bounding boxes; có blur nhẹ, thiếu trường, vùng bị che và ngày nguồn sai. Gold unreadable không lưu giá trị bí mật trước khi che; absent khác unreadable. Ngày sai nhìn thấy được giữ nguyên trong gold.

PNG và annotation UTF-8/LF có SHA256. Parent IDs được chia trước phép biến đổi; mỗi parent hiện có một ảnh. Giữ số 0, dấu Việt và strict types. Font hệ thống chỉ tham chiếu tên/hash, không phân phối font. Template tự thiết kế, tên/đơn vị/số là hư cấu, có dấu synthetic trên trang.

Generator/labeling cùng nguồn nên review nhãn và kiểm tự động là hai loại bằng chứng riêng. Không tuyên bố toàn bộ 150 ảnh/900 trường đã được người review độc lập. Chưa đại diện ảnh chụp thật, chữ viết tay, đa trang hoặc mọi hóa đơn.

[Audit mẫu ngày 18/11/2026 — issue #5](../../docs/data/baseline-review-2026-11-18.md) ghi 18 ảnh/108 trường do Codex đối chiếu, coverage toàn bộ splits/parent/hash và giới hạn template dùng chung. Sau snapshot đó, [Tuấn trực tiếp xác nhận human QA ngày 19/11](https://github.com/teamfuturetime/document-inteligence/issues/5#issuecomment-7002179423) đúng 18 ảnh/108 trường (104 present, 2 absent, 2 unreadable), và [Leader chốt acceptance #5](https://github.com/teamfuturetime/document-inteligence/issues/5#issuecomment-7003477309). Đây không phải QA toàn bộ 150 ảnh hoặc một lượt review mới của agent; giữ nguyên audit/nhãn lịch sử. [Đối chiếu #78 ngày 02/12](../../docs/reports/ocr-baseline-2026-12-02/data-qa.md) ghi checks/fingerprints hiện hành. Chạy `uv run --project backend --locked python scripts/audit_product_data.py` để in audit hiện tại; `check_data.py` cũng kiểm status/null/type và nội dung nhãn trùng chéo split, không chạy OCR.

Development phục vụ sửa rules; validation chọn policy; test chỉ dùng sau khi chốt. Report nêu split/support/exclusions và model/config/source versions. Tạo lại với font/runtime khác phải tăng dataset version, cập nhật hashes và chạy lại evidence; không sửa gold theo prediction.
