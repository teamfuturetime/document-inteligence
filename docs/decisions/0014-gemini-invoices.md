# ADR 0014 — Gemini cho hóa đơn PRODUCT_MVP

> Cập nhật tại `394096c2` · [PR #216](https://github.com/teamfuturetime/document-inteligence/pull/216) đã tích hợp provider tùy chọn. Mốc #85 vẫn độc lập. Nội dung gốc bên dưới ghi bối cảnh lúc đề xuất.

Đề xuất, chờ nhóm chốt thứ tự tích hợp với #85 và Discussion #104.
Kế thừa ADR0008, 0010, 0011, 0012. Giữ FOUNDATION và đơn đề nghị độc lập.
Đây là nhánh thử nghiệm local. Chưa thay quyết định nghiệm thu Local của nhóm.

Web → FastAPI (owner, giới hạn upload, đồng ý cho từng lần gửi) → SQLite queued
→ worker xác minh SHA và render một trang → Gemini generateContent → validation
→ dự đoán bất biến → review theo revision → confirmed JSON. Local đi qua cùng
hàng đợi nhưng chỉ gọi Tesseract. Không chuyển sang Local hoặc thử lại cùng model. Theo yêu cầu bổ sung của
owner, cho phép một lần dự phòng tới Gemma 4 31B trong cùng Google API khi
lỗi model, quota, mạng, timeout, kết quả sai cấu trúc hoặc bị cắt. Không thử
lại khi sai khóa, thiếu quyền, nội dung bị chặn hay cấu hình sai. Lưu lý do
và model thực tế, kể cả khi cả hai thất bại.

Chỉ DATA-01 synthetic/sample hợp lệ được phép gửi. Không gửi dữ liệu cá nhân,
bí mật, tên tệp, đáp án hoặc bản sửa. Không dùng Files API. Google có thể dùng
dữ liệu dịch vụ miễn phí để cải thiện dịch vụ. Xác minh điều khoản, lưu giữ,
hạn mức và giá của dự án trước khi cho phép gửi. Mỗi run tối đa hai request,
mặc định 5 MiB đầu vào, 16 triệu pixel, 60 giây cho Gemini và 120 giây cho Gemma, 8192 token đầu ra. Không cam
kết miễn phí. Thiếu cấu hình chặn trước khi xếp hàng. Mất mạng, lỗi khóa,
quota, timeout hoặc phản hồi sai phải báo lỗi để người dùng quyết định chạy lại.

- https://ai.google.dev/gemini-api/terms
- https://ai.google.dev/gemini-api/docs/pricing
- https://ai.google.dev/gemini-api/docs/structured-output

## Phân rã local, chưa đăng GitHub

Mỗi dòng là đầu ra cho issue/PR riêng khi được duyệt. Tạo từ main hoặc
ghi base phụ thuộc, thêm mã issue thật sau khi kiểm tra trùng.

1. docs/invoice-provider — ADR và quyền gửi, rà soát cùng #85.
2. feat/gemini-config — file riêng, allowlist, kiểm thử offline.
3. feat/invoice-contract — ô, dòng, revision, export và generated checks.
4. feat/gemini-provider — client, prompt và mapping, test mock sau 2–3.
5. feat/invoice-validation — số học VND, kiểm tra thiếu dữ liệu sau 3.
6. feat/invoice-runs — lưu nguồn theo run, quyền gửi, worker và test API sau 4.
7. feat/invoice-review — lưu nháp, xác nhận, JSON và kiểm thử SQLite sau 5–6.
8. feat/web-provider — chọn provider, consent, lịch sử và lỗi sau 6.
9. feat/web-items — sửa ô, dòng và cảnh báo, test web sau 7–8.
10. test/invoice-items — HD04/09/10 và runbook nghiệm thu sau 9.
