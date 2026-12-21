# Đánh giá mở rộng OCR trước khi tích hợp — #12

Đề xuất cho [#12](https://github.com/teamfuturetime/document-inteligence/issues/12), dựa trên nền hóa đơn và đơn đề nghị tại `main@921541d`. Căn cứ phân loại theo đọc mã nguồn, test và tài liệu của nhánh gốc. Lượt này không chạy lại engine bên ngoài, gọi dịch vụ hoặc tải model.

## Cập nhật sau khi tích hợp Gemini ngày 19/12/2026

Tại `main@e3420d6`, [PR #216](https://github.com/teamfuturetime/document-inteligence/pull/216) đã vào main qua merge commit `51b22ca`. Bảng khảo sát bên dưới là đánh giá các nhánh lịch sử trước khi có phần tích hợp này. [ADR0014](../decisions/0014-gemini-invoices.md) vẫn ghi trạng thái đề xuất và [#85](https://github.com/teamfuturetime/document-inteligence/issues/85) chưa nghiệm thu local. Cần phân biệt code đã tích hợp, phạm vi được nhóm chốt và chất lượng đã nghiệm thu.

| Hạng mục #12 | Hiện trạng trên nền chung | Còn cần xác minh/đề nghị |
| --- | --- | --- |
| Provider Google và luồng local | [Gemini adapter](../../backend/src/docintel/adapters/gemini.py), [DocumentService](../../backend/src/docintel/services/documents.py) và [ADR0014](../decisions/0014-gemini-invoices.md) kế thừa một backend/SQLite; Local vẫn dùng Tesseract, Google chỉ cho hóa đơn, tối đa một Gemma fallback đã cấu hình. PR #216 giữ lịch sử tác giả và các mốc #208–#215. | Chốt thứ tự tích hợp và tiêu chí nghiệm thu của #207/#40, không dùng trạng thái merged để suy ra đã đạt #85. Kiểm tra chi phí và điều khoản theo quyết định của nhóm trước các lượt gọi thật tiếp theo. |
| Schema và policy hóa đơn | [Domain hóa đơn v2](../../backend/src/docintel/domain/invoice.py), [domain documents](../../backend/src/docintel/domain/documents.py) và generated contracts phiên bản app 0.7.0 bổ sung dòng hàng và validation tổng. Local và đơn đề nghị vẫn xuất JSON v1; Google có JSON v2. | Policy VT-045 là hướng khác và chưa được port. Nếu cần policy mới phải quyết định version và tương thích v1/v2, revision/confirm/export lịch sử trước khi sửa. Không áp rule hóa đơn cho đơn đề nghị. |
| DATA-01 và quyền gửi | [API upload/reprocess](../../backend/src/docintel/api/documents.py) giới hạn origin synthetic/sample và có provider/consent. Cấu hình khóa riêng, không gửi tên tệp/gold, SQLite giữ owner và revision. [Test luồng Gemini](../../backend/tests/test_gemini_flow.py) dùng Google mock. | Xác nhận quyền thực tế với mẫu được phép và consent từng lượt; nhãn `data_origin` do client khai không chứng minh nguồn ảnh thật. Kiểm tra thiếu consent, stale run và bảo toàn lịch sử; [PR #230](https://github.com/teamfuturetime/document-inteligence/pull/230) bổ sung hồi quy độc lập, chờ review. Không mở rộng sang dữ liệu cá nhân hoặc provider khác nếu chưa có scope. |
| Dataset và evidence | [Evidence Gemini](../evidence/gemini-invoices.md) ghi ba ảnh HD04/09/10 synthetic cùng bố cục; kết quả thật được nhóm ghi ở lần thử và HD10 đã được dùng điều chỉnh prompt. Không có confidence hoặc tọa độ Google ở phiên bản này. | Giữ riêng metric Google và Local, pin model/prompt/schema/manifest và lập tập independent riêng trước công bố benchmark. Không coi HD10 sau điều chỉnh là holdout, không mượn điểm #81 cho Google/CCCD/đơn sinh viên. |
| Không regression local | [PR #195](https://github.com/teamfuturetime/document-inteligence/pull/195) đã tích hợp validation PSM 6/4 trên 30 mẫu Local. [PR #196](https://github.com/teamfuturetime/document-inteligence/pull/196) và [PR #205](https://github.com/teamfuturetime/document-inteligence/pull/205) đang review native preflight và verifier. | Candidate freeze, regression final native và #85 còn chờ. Android hiện chỉ hỗ trợ xác minh JSON v1 theo [runbook](../operations/gemini-invoices.md); nghiệm thu v2 cần task Android riêng. |

Đối chiếu 32 test offline Gemini/config/adapter/invoice cells/document ownership đạt tại cây kiểm thử ghi trong PR #230. Đây là kiểm thử tính năng trên mock, không phải đánh giá model. Lượt đánh giá #12 hiện tại không gọi Google, không chạy holdout, không nhập khóa và không thay default.

**Phạm vi còn mở:** nhu cầu policy, CCCD, đơn sinh viên, OCR.space và provider VLM khác vẫn cần quyết định riêng. Không tạo thêm production app. Đề nghị nhóm xác nhận quan hệ giữa #12, #207 và #85 trước khi giao port mới; #12 tiếp tục theo dõi phần nghiệm thu và phạm vi chưa chốt.

## Khảo sát lịch sử các nhánh trước Gemini

| Phương án | Bằng chứng hiện có và điểm lệch nền | Đề xuất |
| --- | --- | --- |
| Chính sách hóa đơn | [VT-045 tại 69106d4](https://github.com/teamfuturetime/document-inteligence/tree/69106d4/backend) có policy JSON `invoice-policy-1`, loader strict/fail-closed và test riêng. Đó là workflow stateless. Nền docintel có `hoa_don`, integer VND và ràng buộc an toàn cho JSON. | Ưu tiên trước nếu nhóm thực sự cần cấu hình mức trần. Port loader/ý tưởng và tests vào domain hiện có, không mang schema khác. |
| Đơn sinh viên | [Solo tại c884a0b](https://github.com/teamfuturetime/document-inteligence/blob/c884a0b/solo/backend/src/ai02_solo/contracts.py) có schema `application`, aliases, rules và bộ mẫu riêng. Nền đã có `don_de_nghi`; tên trường, required fields và validation cần đối chiếu. | Map từng trường và thử trên bộ dữ liệu riêng trước. Giữ schema hiện tại nếu chỉ khác alias/bố cục. |
| CCCD | [Thao tại 760ccdc](https://github.com/teamfuturetime/document-inteligence/tree/760ccdc/ai_service) có rules/classification cho `cccd`; [Trí tại 66074f4](https://github.com/teamfuturetime/document-inteligence/tree/66074f4/ai_service) dùng `identity_card` và tập trường khác. Có implementation để tham khảo, chưa có kết quả nghiệm thu trên docintel. | Hoãn đến khi có nhu cầu và schema được duyệt. Chỉ tạo tài liệu hư cấu, tránh thông tin nhận dạng thật. |
| OCR.space | [Tài liệu solo tại c884a0b](https://github.com/teamfuturetime/document-inteligence/blob/c884a0b/solo/docs/ocrspace.md) ghi thử API thật trên synthetic trong app solo. Khác provider, hình thức gửi ảnh, giới hạn và mapping evidence. | Hoãn. Cần đặc tả dữ liệu được quyền gửi, quota/chi phí, key backend và đánh giá tách riêng. CI PR dùng test transport offline. |
| VLM local hoặc API | [Tài liệu solo tại c884a0b](https://github.com/teamfuturetime/document-inteligence/blob/c884a0b/solo/docs/vlm.md) có adapter và kiểm thử transport giả lập. Chưa có kết quả model thật trên các ca nền. | Hoãn đến khi có giả thuyết lỗi và ngân sách cho phép. Chọn một provider, pin model/prompt/schema, đo riêng OCR+rules và VLM. |

## Phạm vi đề nghị nếu nhóm duyệt một đợt triển khai

**Policy hóa đơn local là lát cắt đầu tiên.** Tách thành task riêng sau khi xác nhận nhu cầu cấu hình mức trần. Phác thảo acceptance:

1. Dùng `hoa_don` và validator backend làm nguồn chuẩn. Policy bất biến theo lần đánh giá, có version/hash và trần nguyên VND trong miền JSON an toàn. Không áp rule hóa đơn cho đơn đề nghị.
2. Trước khi ghi bất cứ cấu hình mới vào runtime, chốt nghĩa của policy đối với draft đã lưu, revision đã xác nhận và JSON lịch sử. Đề xuất giữ export hợp lệ đã xác nhận theo policy tại thời điểm confirm; lần confirm mới dùng policy hiện hành. Nếu cần persist policy ID theo revision, mở migration/contract task và bổ sung kiểm thử nâng cấp dữ liệu.
3. Bộ tests gồm đúng trần/vượt trần, config sai kiểu/thiếu/duplicate keys, ngày không hợp lệ, explicit-null, retry và restart; so trước/sau trên cùng quy trình. Policy lỗi cần báo rõ, không âm thầm dùng mặc định.
4. Với parser/OCR không đổi, đánh giá chính là mapping contract và validation. Nếu rule extraction thay đổi, lập bộ synthetic riêng theo loại, giữ splits theo parent/layout, report field-level/support/errors và confidence/abstention. Giữ provenance nguồn, quyền sử dụng, phiên bản schema/validation, engine/config và giới hạn mẫu. Không dùng điểm hóa đơn cho CCCD hoặc đơn sinh viên.

Điều kiện bàn giao cho mọi đề xuất đã được chọn: một adapter trong nền chung, không gộp ứng dụng khác, không thêm secret vào PR, test local/native upload → review → confirm → export cho hóa đơn và đơn đề nghị còn đạt. Khi schema contract đổi, tăng version, sinh lại OpenAPI/types/examples và chạy roundtrip revision/export.

## Quyết định còn cần nhóm chốt

- Có cần policy cấu hình thực tế hay giữ trần an toàn đang có?
- Nếu chọn policy, approval của ai quyết định version và tác động lên confirmed revisions?
- Các hướng tài liệu và provider khác để backlog đến khi có nhu cầu, dataset và phương án kiểm chứng độc lập.

## Update after the Paddle Local experiment

At main `8b1d8118`, the optional Paddle CPU research and environment
(PR #258 and #259) have merged. Adapter/source evidence PR #264/#265 and
Local selection PR #266 remain in review. The experiment is invoice-only;
it retains five-field extraction and the source coordinate frame. The
experimental profile does not replace the default Tesseract engine,
integrate CCCD, add a student form, or authorize a new external service.
The current Android operational parser requires a separate compatibility
decision before enabling the new profile for that client.

The three manifest-verified synthetic development images HD04/09/10 were
executed with both native engines (PR #267/#268). They provide partial
development evidence only: Paddle returned three correct invoice numbers
and abstained on twelve other field instances; Tesseract returned six
correct, six missing and three wrong fields. Seven intended images remain
unavailable; no new metric is transferred to another document type.

Prior PR #28 and #231 are integrated. The owner previously approved the
assessment scope and deferred implementation pending #85. #85 remains
open. The current decision requested on #12 is whether to keep policy,
CCCD, student applications and other providers deferred or define a
separate acceptance for a specific port. Existing provider authorization,
data permission, schema/validation versioning and independent dataset
requirements continue to apply.

## Ma trận nghiệm thu chi tiết

Xem [ma trận ứng viên và điều kiện port](extension-port-acceptance-issue-12.md)
để đối chiếu mapping schema, nguồn, quyền dữ liệu, evidence và regression
trước khi owner chốt issue triển khai.
