> 04/12/2026: owner cho phép Android client song song theo [ADR0012](../decisions/0012-parallel-android-client.md); Tuấn/Trí phụ trách. Nghiệm thu chất lượng/phát hành vẫn có gate riêng.

> Phạm vi consolidation 12/11/2026: OCR hóa đơn local một người dùng; auth/mở rộng giai đoạn sau. Đơn đề nghị có sẵn được giữ. [ADR0008](../decisions/0008-primary-invoice-platform.md) là quyết định nền hiện hành; phần FOUNDATION lịch sử dưới đây không phủ nhận product code đã có.

Đề xuất issue #11 ngày 18/11/2026 bổ sung session **opt-in** trên SQLite/FastAPI hiện có,
theo [ADR0011](../decisions/0011-authentication-ownership.md). Default local giữ nguyên;
PR cần review phạm vi và nghiệm thu trước tích hợp, không tự mở deployment public hoặc đổi DB/framework.

# Phạm vi và nguồn yêu cầu

## PRODUCT_MVP — mở rộng export theo owner, EX-01

Cập nhật21/12/2026 trên main3ddf4cd6: năm formats và web selectors đã tích hợp;
invoice v2 gồm headers/items theo mappings hiện hành. Xem [runbook #141](../product/export-runbook.md)
và [post-merge140](../reports/export-post-merge-140.md). Final acceptance/packet
delivery PENDING; không thay gates84/85. Các đoạn EX-01 dưới đây là phạm vi lúc
đặc tả, không phủ nhận implementation v2 sau đó; không mở batch/Android export UI.

Cập nhật 09/12/2026: [#128](https://github.com/teamfuturetime/document-inteligence/issues/128)
và [#129](https://github.com/teamfuturetime/document-inteligence/issues/129) ghi nhận
mở rộng xuất từng hóa đơn/đơn đề nghị đã xác nhận sang XLSX/DOCX/PNG/PPTX.
[ADR0013](../decisions/0013-confirmed-document-export-formats.md),
[đặc tả file](../product/export-formats.md), [API/snapshot](../product/export-api.md)
và [ca synthetic](../testing/export-acceptance.md) là thiết kế, chưa là feature đã triển khai.

Giữ nguyên MVP-06 (backend xuất bản persisted confirmed hợp lệ), MVP-04 (review/null),
MVP-05 (validation), DATA-01 (synthetic/sample) và JSON hiện hành. Bốn định dạng mới
là **PRODUCT_MVP do owner giao**, không yêu cầu bắt buộc mới của môn học hoặc thay
rubric COURSE_REQUIRED. Mẫu báo cáo cố định, không batch, custom templates, line items,
ảnh nguồn/phục dựng bố cục gốc hoặc Android export UI. Auth/owner/run/revision gates
giữ nguyên; nghiệm thu cuối #85 vẫn có dependency/gate riêng.

EX-01 chỉ đặc tả, không renderer/API/frontend mới, dependency/font binary hoặc đổi
export schema/DB. Tình trạng và bàn giao nằm ở [product traceability](product-traceability.md).

## Nguồn và lịch sử nền

**Cập nhật 24/10/2026:** người dùng yêu cầu triển khai cả sản phẩm trên nhatquang. Phần foundation-only bên dưới là phạm vi lịch sử của lượt khởi tạo. Phạm vi mới ở [ADR 0007](../adr/0007-product-on-nhatquang.md), [kiến trúc](../product/architecture.md) và README; không phải xác nhận nhóm đã chọn nền chung hoặc thay rubric.

Nguồn giao việc: `AI02_CODEX_REPOSITORY_FOUNDATION.md`, phiên bản 1.0, ngày 05/10/2026, do người dùng cung cấp. Repository ban đầu chỉ có README và Git; giữ lịch sử, remote `teamfuturetime/document-inteligence`, nhánh `nhatquang` và không có thay đổi chưa commit. Không có AGENTS.md hiện hữu được tìm thấy trong repository/các thư mục cha đã kiểm tra.

## COURSE_REQUIRED — thông tin giảng viên đã cung cấp

| Mục | Nội dung gốc |
| --- | --- |
| Mã đề tài | AI-02 |
| Tên đề tài | Document Intelligence cho biểu mẫu tiếng Việt |
| Bài toán / mục tiêu | Trích xuất trường dữ liệu từ hóa đơn/đơn từ mẫu và cho người dùng sửa kết quả trước khi xuất JSON |
| MVP bắt buộc | OCR; schema extraction; confidence; review UI; validation; export; synthetic/sample data only |
| Công nghệ gợi ý | Python; OCR; vision-language model; React/Vue |
| GitHub evidence bắt buộc | Golden dataset; field-level metrics; error taxonomy; model/config versioning |

Không có rubric, số người/số ảnh tối thiểu, deadline, điểm số hay cam kết độ chính xác đã biết. Không giả định bắt buộc hỗ trợ đồng thời hóa đơn và đơn từ. VLM là gợi ý, chưa phải engine bắt buộc.

## FOUNDATION_REQUIRED

Nền phải chạy local được, có backend/frontend, contract nguồn chuẩn, normalization/validation có tests, interface OCR/extraction, fixture có provenance, evaluator kiểm tra được, CI/config collaboration, backlog/ADR và verification trung thực. Đánh giá AI dùng prediction trước review; fixture không là evidence chất lượng model. Không gọi AI trả phí/tải model lớn chỉ để dựng nền.

## PROVISIONAL và FUTURE_OPTION

Đơn đề nghị đánh máy, 7 trường, một trang, PNG/JPG; React + FastAPI, SQLite dự kiến cho MVP, uv/npm, không job queue: provisional, xem [decision log](../adr/README.md). OCR engine, lựa chọn hỗ trợ hóa đơn, quy mô dataset, ngưỡng chất lượng, tên/handle/deadline/budget: TBD, do vai trò điều phối phối hợp nhóm xác nhận qua BL-001/002/008/010. PDF, VLM, line items, chữ viết tay, đa trang: future option; cần ADR riêng. Không tự làm fine-tuning, thanh toán, đa tổ chức hoặc hạ tầng phân tán.

Foundation không triển khai upload, OCR/extraction thật, persistence, review sửa/lưu/xác nhận hoặc export từ revision lưu. [Backlog](../planning/backlog.md) mô tả các bước đó. Validation đạt không chứng minh khớp ảnh; OCR đúng chữ không chứng minh ánh xạ đúng; confidence chưa calibrated không phải xác suất đúng. Thiếu bằng chứng phải abstain/null.
