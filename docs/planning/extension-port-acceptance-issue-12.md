# Ma trận nghiệm thu các hướng mở rộng – #12

Tài liệu tiếp nối [đánh giá #12](extension-assessment-issue-12.md), tại main
`3ddf4cd6`. [#85](https://github.com/teamfuturetime/document-inteligence/issues/85)
vẫn là gate do owner yêu cầu. Các mục dưới đây là điều kiện nghiệm thu
đề xuất cho một port nếu được giao. Chưa có quyết định triển khai các
schema mới, provider mới hoặc thay validation nền.

## Policy mức trần hóa đơn (VT-045)

Nguồn đã đọc tại `69106d4`, commit triển khai `178cd3ab` của tuanqtb123,
[loader](https://github.com/teamfuturetime/document-inteligence/blob/69106d4/backend/app/services/invoice_policy.py)
và [validation](https://github.com/teamfuturetime/document-inteligence/blob/69106d4/backend/app/services/validation.py).
Code gốc dùng JSON strict, duplicate-key rejection, schema
`invoice-policy-1`, max_total_amount nguyên VND trong miền JSON an toàn.
Loader đọc mỗi lần, lỗi cấu hình không dùng mặc định; test và workflow gốc
stateless, chưa có revision/confirm của nền chung.

| Đầu ra đề xuất | Điều kiện nghiệm thu |
| --- | --- |
| Mapping policy | Chỉ thu hẹp trần của total_amount cho hoa_don; không thay v1/v2 field mapping hoặc tax reconciliation. Policy version/hash gắn vào quyết định confirm nếu owner duyệt. |
| Hiệu lực theo thời gian | Draft đang mở được kiểm trên policy hiện hành; export đã confirm giữ kết quả đã quyết định. Cần quyết định migration nếu lưu snapshot mới. |
| Dữ liệu riêng | Tạo synthetic đúng trần, vượt trần, 0, max-safe, null, kiểu bool/float, draft trước và sau đổi policy; không dùng tỷ lệ OCR để đo validation policy. |
| Evidence | Giữ source span và prediction cũ; validation issue chỉ ghi rule/policy version, field ID, không tạo confidence hay sửa máy. |
| Kiểm tra | Loader fail-closed khi file mất, JSON/encoding hoặc khóa trùng; test concurrent replacement, rollback, revision/confirm/export, invoice v1/v2 và đơn đề nghị regression. |

## CCCD và giấy tờ nhận dạng

Đọc [rules của Thao](https://github.com/teamfuturetime/document-inteligence/blob/760ccdc/ai_service/extraction/rules.py)
tại commit `760ccdc` (thao-181) và
[schema của Trí](https://github.com/teamfuturetime/document-inteligence/blob/66074f4/ai_service/extraction/schemas.py)
tại `66074f4`, source commit `43212f07` (Nguyen Cong Tri).
Thao nhận kind cccd/cmnd với cccd, full_name, birth_date, gender,
nationality, hometown, address và nhóm trường chung. Trí dùng
identity_card với id_number, full_name, date_of_birth, address,
ExtractedField confidence/source_text và model_version rules-v1.

| Trường đề xuất | Thao | Trí | Quyết định |
| --- | --- | --- | --- |
| Số nhận dạng | cccd | id_number | String bảo toàn số 0; phân biệt CMND/CCCD nếu schema được duyệt |
| Họ tên | full_name | full_name | NFC; giữ dấu và review riêng |
| Ngày sinh | birth_date | date_of_birth | Date ISO; không suy diễn từ số ID |
| Địa chỉ | address | address | Chuỗi nhiều dòng, evidence spans riêng |
| Giới tính/quốc tịch/quê quán | Có | Không | Chưa yêu cầu; không tạo giá trị giả |

Nền docintel chưa có DocumentType identity_card. Trước port cần schema ID/version
và validation version độc lập, permission lấy dữ liệu và xử lý retention do owner
chốt. Chỉ sử dụng mẫu giấy tờ tưởng tượng với định danh hư cấu, tránh số/ảnh
cá nhân thật; dataset có manifest hash, provenance, split theo bố cục.
Mỗi giá trị cần liên kết source span nếu OCR có hình học; source_text hoặc
confidence heuristic gốc không thay thế source frame thật. Test ambiguity CMND/CCCD,
số đầu 0, ngày không hợp lệ, tên Unicode, trường nhiều dòng, thiếu evidence và
explicit-null; đánh giá field-wise trên dataset riêng. Không gọi native CCCD
hay khẳng định nhánh lịch sử đã được port.

## Đơn đề nghị sinh viên

[solo contracts](https://github.com/teamfuturetime/document-inteligence/blob/c884a0b/solo/backend/src/ai02_solo/contracts.py)
tại `c884a0b`, source commit `378d8823` của canhtungdz, schema
`solo-1.0`. Nền hiện hành giữ `don_de_nghi@1.0.0`.

| solo application | DocIntel don_de_nghi | Tương thích |
| --- | --- | --- |
| applicant_name | full_name | Ánh xạ tên tiếng Việt |
| student_id | student_id | Giữ string, kiểm zero đầu; giới hạn/pattern có thể khác |
| recipient | Không có tương ứng | Cần yêu cầu schema riêng nếu là compulsory |
| request | request_content | Cần kiểm multiline, ký tự và max length theo nền |
| submission_date | request_date | Chuẩn hóa ISO và ngày thực |
| Không có | date_of_birth, class_name, faculty | Không bù từ trường khác hoặc dữ liệu ngoài ảnh |

Tập mẫu solo có manifest riêng
[golden-v1](https://github.com/teamfuturetime/document-inteligence/blob/c884a0b/solo/data/golden-v1/manifest.json).
Chỉ tái sử dụng mẫu khi xác minh synthetic/sample, nguồn được phép, nhãn
khớp schema. Không gộp metadata fixture và native. Đề nghị dataset ứng
viên có layout, trường hiện diện/vắng mặt, dòng dài, tiếng Việt có dấu và
ngày invalid. Chấm metric riêng theo schema, với abstain/false positive
khi trường không có evidence; không lấy số liệu hóa đơn.

Acceptance sau khi nhóm chốt: nếu chỉ thêm alias, giữ schema nền và
version rules; nếu cần recipient hoặc bỏ các trường bắt buộc, lập
schema/validation version mới, generated types, migration/compatible export
và tests persisted review. Xác nhận old invoice/application workflow vẫn
đạt native. Chưa có port hay thay đổi domain.

## Provider OCR.space

[Solo OCR.space adapter](https://github.com/teamfuturetime/document-inteligence/blob/c884a0b/solo/backend/src/ai02_solo/ocrspace.py),
source commit `c981d444` của canhtungdz, và
[ghi chú thử nghiệm](https://github.com/teamfuturetime/document-inteligence/blob/c884a0b/solo/docs/ocrspace.md)
ghi đã gọi API thật trên synthetic trong solo. Lượt khảo sát này chỉ đọc
source/evidence lịch sử, không gọi lại dịch vụ hay kiểm quota/key.

Nếu owner chọn provider, dùng adapter trong backend hiện tại. Cấu hình API
key chỉ phía server, opt-in/consent mỗi run, chỉ dữ liệu có nguồn/quyền
gửi được xác minh. Tài liệu được truyền ra mạng cần tách rõ với Local.
Schema domain giữ loại được chọn, mapping provider output về source
frame và span thật; OCR text thiếu geometry không gán bounding box giả.
Ghi provider, phiên bản/config/revision response phù hợp, thời gian và
error code, không lưu token hay raw canary vào Git.

Acceptance offline gồm missing key, opt-out, invalid response, timeout,
quota/rate limit, HTTP failure, data origin, no fallback và hash input
khớp run. Chỉ chạy native service sau khi có quyền; dataset synthetic
riêng, manifest/labels tách khỏi inference, report từng mẫu và error/field
metrics/geometry coverage. Không chuyển trực tiếp điểm solo sang nền.

## VLM local và VLM API

[Solo VLM adapter](https://github.com/teamfuturetime/document-inteligence/blob/c884a0b/solo/backend/src/ai02_solo/vlm.py)
source commit `8925cb01` của canhtungdz và
[tài liệu VLM](https://github.com/teamfuturetime/document-inteligence/blob/c884a0b/solo/docs/vlm.md)
mô tả local Ollama và API multimodal với transport giả lập.
Tài liệu không xác nhận native model, độ chính xác hoặc runtime thực tế.

Cần lựa chọn một hypothesis cụ thể, loại tài liệu, model/version/digest,
prompt version/hash và schema/validation version trước chạy. Với local,
chỉ tải weights sau khi owner duyệt license/tài nguyên; không tự download
lúc upload. Provider từ xa cần quyền dữ liệu, consent, giới hạn chi phí
và secrets server riêng. Kiểm tra model digest, output schema strict,
invalid JSON, token budget, deadline, mất kết nối, dữ liệu không có
evidence, review/null preservation và no fallback. VLM không tự cung cấp
confidence calibrated; thiếu geometry phải thể hiện mức evidence thực.
Dataset riêng, đóng băng split/hash trước inference, chấm field/abstention,
lỗi cấu trúc và latency; tách mock, native development và independent
validation.

Gemini invoice v2 hiện hành là integration đã có nguồn và gate riêng.
Không tự alias VLM solo thành Gemini/Gemma hoặc thay default Local.

## Nghiệm thu nền và chốt phạm vi

Thực hiện native Tesseract trên checkout main 3ddf4cd6 cùng các commit
tài liệu ở nhánh này. Dùng session auth, native model đã pin, Gemini
disabled và runtime tạm. Lệnh

`uv run --project backend --locked python scripts/verify_product.py --auth-mode session --output runtime/issue12-main-regression.json`

Kết quả 26/26 checks đạt, bao gồm hóa đơn, đơn đề nghị, PDF,
review/persist/confirm/export, ownership và lịch sử run. Đây là kiểm tra
hồi quy nền; chưa chứng minh một ứng viên mở rộng port xong.

Receipt SHA-256 `820ff93d67b16ce3f0329b3c68a70fe9f9d7b93ea7690928c6dbe5f5f74e1c0e`.

Để chuyển một ứng viên sang implementation, cần owner ghi quyết định ở #12
hoặc issue/ADR riêng gồm đầu ra, schema/validation version, nguồn và quyền
dataset, provider/runtime được phép, bằng chứng cần lưu, dependencies và
reviewer. Sau nghiệm thu baseline #85, mỗi port được duyệt mới có PR
triển khai, regression native và evidence riêng. Giữ #12 mở nếu quyết định
phạm vi còn pending; không coi các mock/historical artifacts là kết quả
native hiện tại.

## Baseline refresh after OCR evidence and Android integration

On main 61b978389f7e7c5b928b76700501e7fe4ccc68bc, the session native
product verifier passed 26/26 checks using Tesseract 5.4.0.20240606
(vie/eng, prediction source model for invoice, application and PDF).
The run used the existing pinned tessdata directory outside Git with a
temporary isolated runtime, and Gemini disabled. Run:

```powershell
uv run --project backend --locked python scripts/verify_product.py --auth-mode session --output runtime/issue12-main-61b97838.json
```

The local receipt SHA-256 is
85cd14c5b43e3e8747f6af90bd96b0913f1200eb80df69bf2c3d69fe9c74cdc9.
The native checks included persisted review, explicit null, confirmed JSON
export, stale revision guards, session ownership, PDF raster/source evidence
and restart persistence. This is updated baseline regression evidence for
the extension assessment. Paddle remains opt-in with separate #237 evidence;
the optional extension candidates still require owner authorization and
the #85 acceptance gate. The source and data permissions for each candidate
remain as recorded above.
