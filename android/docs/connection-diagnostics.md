# Thông tin chẩn đoán kết nối #289

MVP-04/MVP-05/MVP-06, DATA-01; kế thừa session/probe và profile #283/#284
([ADR0012](../../docs/decisions/0012-parallel-android-client.md)). Trong thẻ kết nối,
chọn **Thông tin chẩn đoán** để mở màn chỉ đọc; Đóng hoặc Back quay lại màn trước.
Mở/đóng màn không tự gọi mạng. Nút **Kiểm tra lại** dùng `SessionViewModel.refresh()`
hiện có: GET readiness, capabilities, auth/session. Không có endpoint mới, doctor,
model initialization, config/provider write, upload, share, clipboard hay export file.

## Dữ liệu hiển thị và giới hạn

- App version/code lấy từ installed BuildConfig. Backend `app_version` lấy từ GET
  readiness hiện có, giữ chuỗi phiên bản số `major.minor.patch` (mỗi phần tối đa4 số).
  Chuỗi lạ/prerelease/missing hiển thị **Không rõ / chưa có dữ liệu**, không phản chiếu
  tùy ý response vào support screen. Không đổi auth/admission vì định dạng version lạ.
- Profile nhận diện unconfigured, fixture, Tesseract và PaddleOCR; readiness và
  `ocr_ready` giữ hai nghĩa riêng. Backend not-ready/503 là giá trị thật, không fallback.
- Schema/media chỉ dùng enum allowlist; mục chưa nhận diện hiện unknown, không in chuỗi
  lạ. Danh sách rỗng đã xác minh khác với metadata chưa có. Giới hạn upload là số byte
  dương do backend công bố, không phải giới hạn mới hoặc cam kết picker Android hỗ trợ PDF.
- Giữ parser operational fail-closed: thiếu/trùng/sai kiểu/unknown profile vẫn không được
  coi là kết nối tương thích. Khi probe/session thất bại, màn ghi chưa xác minh và ẩn
  metadata, không hiển thị error text/raw response. Không nới contracts của #283.

`ConnectionDiagnostics` chỉ chứa version đã lọc, enum profile/schema/media, hai Boolean
và upload bound; collections là bản sao immutable. Nó không nhận endpoint/login origin,
password, cookie/CSRF/token, owner ID, Google model/error string, features tùy ý,
source/destination URI, filename, document payload hoặc raw exception/log. UI chỉ nhận
snapshot này cùng app version và các cờ kiểm tra, không nhận SessionUiState hay documents.
Không lưu snapshot vào SavedState/preferences/DB/log hoặc tự chia sẻ ra ngoài.

Snapshot được tạo sau khi cả probe và session GET của cùng refresh hoàn tất, rồi publish
qua epoch guard sẵn có. Bắt đầu operation mới, login/logout, cancel, background,
disconnect hoặc đổi endpoint đều bỏ snapshot ngay. Login/logout không tái dùng metadata
cũ để giả xác minh trong generation mới; bấm Kiểm tra lại để lấy metadata mới (có thể là
kết nối anonymous đã xác minh). Response cũ đến muộn không restore snapshot. Trong lúc
checking/unverified, UI không hiển thị giá trị cũ; app version vẫn có vì là dữ liệu local.

## Kiểm chứng và tái lập

- JVM `ConnectionDiagnosticsTest`: allowlist/redaction/bounds, immutable values,
  partial/unavailable, login/logout/background/cancel/endpoint generation và late responses.
- Compose `ConnectionDiagnosticsScreenTest`: đủ metadata, font130%/cuộn tới dòng cuối,
  unknown/empty khác nhau, canary không xuất hiện, refresh explicit, entry/logout integration.
- `BackendProbeTest` giữ app_version an toàn mà không thêm request; các contract/profile
  guards trước đó được giữ, chỉ cập nhật expected để bao gồm version nay được giữ lại.
- `NativeConnectionDiagnosticsTest` dùng HTTP/session/SQLite thật qua fixture có sẵn
  `android_paddle_profile_server.py` (ready và --not-ready, runtime/port riêng). Đối chiếu
  đúng GET readiness/capabilities/auth/session và document/run/revision/event/write counters.
- `ConnectionDiagnosticsHttpUiTest` mở màn từ MainActivity thật, refresh/logout và
  kiểm counters. Regression stop/resume đưa ActivityScenario về CREATED rồi RESUMED,
  xác minh ON_STOP xóa snapshot và ON_RESUME lấy snapshot mới; đổi backend khi màn
  đang mở phải bỏ snapshot cũ và hiện readiness/ocr_ready của backend mới. Cả hai
  backend giữ document/run/revision/event/write counters, không chạy OCR.
  Screenshot chỉ tạo trong test cache có dữ liệu synthetic, không code app.

Ví dụ fixture (chỉ loopback, không Paddle/OCR hoặc model download):

```sh
PYTHONPATH=backend/src:pipeline/src:backend/tests python backend/tests/android_paddle_profile_server.py \
  --runtime /tmp/diagnostics289-ready --port 18199
PYTHONPATH=backend/src:pipeline/src:backend/tests python backend/tests/android_paddle_profile_server.py \
  --runtime /tmp/diagnostics289-unavailable --port 18200 --not-ready
```

Instrument với `diagnosticsBaseUrl=http://10.0.2.2:18199` và
`diagnosticsUnavailableBaseUrl=http://10.0.2.2:18200` trên AVD riêng. Chạy build debug,
lintDebug, testDebugUnitTest, assembleDebugAndroidTest và các classes trên. Compile
instrumentation không phải native PASS. Ghi SHA/API/ABI, logs/checks và giới hạn ở PR;
khôi phục settings và dừng đúng tài nguyên test. Không dùng fixture làm nghiệm thu
Google/Paddle, API24, release hay thiết bị vật lý; follow-up compatibility #291 giữ riêng.
