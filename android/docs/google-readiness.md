# Android provider readiness — #218

`BackendProbe` đọc hai GET có giới hạn: `/api/v1/readiness` (200/503) và
`/api/v1/capabilities` (200). Health không còn là request bắt buộc trong probe.
Không gửi tài liệu, gọi inference hoặc đọc khóa. Backend/schema vẫn là nguồn chuẩn.

Probe giữ `ocrReady`, `providerMode`, `supportedSchemas`, `features`, giới hạn input
và hai giá trị nullable `geminiModel`/`geminiError`. Backend v1 được bỏ cả hai trường
Google; Local tiếp tục hoạt động theo schema v1. Khi chỉ có một trường Google,
probe giữ giá trị đã nhận, `googleMetadataComplete=false` và Local vẫn dùng được;
Google chỉ mở khi có đủ cả hai trường. Sai kiểu, trùng key, response quá giới hạn
hoặc status mâu thuẫn thì probe từ chối.
Không suy tên model từ `provider_mode` và không tự chọn provider thay người dùng.

## Interface bàn giao cho #221 và #222

- `BackendStatus.providersFor(documentType)` trả `ProviderReadiness(local, google)`
  từ operational metadata. Cần ready, auth mode session và provider mode tesseract,
  paddleocr hoặc unconfigured; fixture/unknown không mở provider.
- Local cần thêm `ocrReady=true`, schema v1 đúng loại và cả ba features
  `ocr`/`extraction`/`persistence` implemented. Tesseract nhận hóa đơn/đơn đề nghị;
  Paddle chỉ nhận `hoa_don@1.0.0` theo backend route hiện hành. Xem [#285](local-paddle-admission.md).
- Google chỉ cho `hoa_don`, cần đủ hai trường metadata, `hoa_don@2.0.0`, model không rỗng/whitespace và
  `geminiError=null`. `ocrReady=false` hoặc feature OCR Local unavailable không
  chặn Google. Lỗi Google không chặn Local đang hợp lệ.
- **UI dùng `session.state.providersFor(documentType)`**, không dùng capability
  public làm chứng cứ đăng nhập. Extension này yêu cầu configured, verified,
  owner hiện hành, không busy/issue. Background, revalidation, 401/logout và đổi
  backend mất quyền ngay; response cũ không khôi phục state của backend mới.
- `UploadAdmission.ready(status, type, provider, sizeBytes, mimeType)` bổ sung
  kiểm tra kích thước dương trong giới hạn và MIME được backend công bố. Gateway
  vẫn phải xác minh lease đúng owner; availability không phải consent hoặc quyền gửi.

| Backend hợp lệ, session đã xác minh | Local | Google cho hóa đơn |
| --- | --- | --- |
| Tesseract + schema v1, thiếu metadata Google | Có | Không |
| Paddle + schema hóa đơn v1, đủ features | Có (chỉ hóa đơn) | Theo metadata Google |
| Google có model + schema v2, Local unavailable | Không | Có |
| Cả hai cấu hình và schema hợp lệ | Có | Có |
| Readiness 503, fixture hoặc không provider hợp lệ | Không | Không |

`UploadWorkspace` hiện tạo operation **LOCAL**; `checkAdmission` theo provider của
operation đã ràng buộc consent trong [#222](google-upload.md). Chuyển loại
tài liệu kiểm lại schema/giới hạn; callback bắt đầu cũng đọc lại session hiện hành.
Retry chưa nhận ACK vẫn cần admission cho POST. Khi đã có document/run được
server nhận, nút tiếp tục chỉ poll GET: không áp lại giới hạn ảnh, MIME hoặc
provider/schema cho một lần gửi mới. Session phải verified, không busy/issue;
context, lease/owner và trạng thái thao tác vẫn phải hợp lệ. Không tự gửi lại POST.
Google-only không bật nút gửi qua transport Local. #221 bổ sung lựa chọn/consent;
#219 đọc v2, #220 bảo vệ review, #222 mới nối POST/GET Google. Không coi `.google`
là cho phép gọi transport cũ, consent đã có hoặc app đã hỗ trợ bảng hóa đơn v2.

## Kiểm tra

JVM: provider matrix, lỗi model/config/schema, input bounds, session gating,
backend switch/late response và 401. Instrumentation: Android JsonReader strict
contracts, chỉ hai GET, Local UI theo loại tài liệu, Google-only không bật Local,
session/cookie/CSRF/owner và cancellation qua fixture HTTP/SQLite synthetic.

Chạy Gradle theo [README](../README.md). Cho nhóm native session proof, chạy
`backend/tests/android_session_server.py` với runtime mới và port riêng, truyền
`proofBaseUrl` vào instrumentation. Decoder/gateway/Compose doubles không phải
Google inference thật. [Kết quả và giới hạn](../../docs/reports/android-google-readiness-218-2026-12-20.md).
