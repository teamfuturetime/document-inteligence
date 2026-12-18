# Source image and OCR evidence data — #185

Data layer cho viewer [#188](https://github.com/teamfuturetime/document-inteligence/issues/188)
và overlay [#189](https://github.com/teamfuturetime/document-inteligence/issues/189).
Backend/domain/OpenAPI tiếp tục là nguồn chuẩn; không thêm endpoint hoặc permission.

## Điểm tích hợp cho UI

Trong composition của viewer, gọi `rememberSourceState(session, document, sourceModel)`.
`SourceViewModel` dùng cùng `SessionClient`/lease và cấu hình endpoint hiện hành. `SourceUiState`
trả phase, issue, evidence và image; chỉ `READY` mới có ảnh. Với implementation Android,
image là `BitmapSourceImage`, lấy `bitmap` khi render. Không giữ bitmap/evidence trong một
`remember` ngoài state đã gate hoặc tự tạo cookie jar/network image loader khác.

`rememberSourceState` chưa được gắn vào UI trong issue này, vì viewer thuộc #188. Nó không render
control; UI cần thể hiện loading/error, gọi `sourceModel.retry()` khi người dùng yêu cầu và
cung cấp mô tả theo `SourceIssue`. Error không tự retry. `AUTHENTICATION` yêu cầu xác minh phiên;
`CAPACITY` cho biết work/cleanup cũ còn chiếm chỗ, không phải server từ chối đăng nhập.

Gate đồng bộ kiểm verified owner, backend/context và Activity RESUMED trước khi trả state,
kể cả trước lúc effect kịp clear ảnh cũ. ON_STOP/dispose hủy đọc và bỏ image/evidence khỏi
state hiển thị. Đổi owner/backend/document/run/input bỏ binding cũ; resume có thể GET lại
sau xác minh. Không có POST, autosave hoặc replay write từ bind/retry/resume.

`BitmapSourceImage.close()` bỏ reference sở hữu và idempotent. Không gọi `recycle()` lên bitmap
đã publish vì composition trước có thể còn vẽ nó; renderer chỉ giữ drawing reference trong
lifetime composition. Ảnh, bytes và context không được lưu vào SavedState/disk. Byte array
network được wipe khi gateway kết thúc; không tuyên bố JVM/Android GC là secure erasure.

## Frame và evidence

- `SourceTarget` gồm document/run/input digest/type và frame `image_width`/`image_height`.
- `SourceEvidence` ánh xạ definitions → field labels/span IDs và spans → source boxes.
  Không copy OCR text, raw field values, confidence hoặc `image_url` vào DTO.
- Box giữ fractional coordinates theo PNG đã chuẩn hóa trên backend. Không áp EXIF của
  input lần thứ hai; không dùng bitmap picker hoặc kích thước sampled bitmap làm frame.
- Single page (`page_index=0`), positive in-frame boxes, finite numbers, unique IDs và
  references hợp lệ được kiểm. Invalid/missing references là lỗi contract; không tạo box giả.
  Field chưa có prediction có danh sách evidence rỗng. Shared span giữa fields được giữ.
- Viewer phải dùng một transform fit/zoom/pan cho cả ảnh và overlay. #189 cần kiểm tap ở
  100/150/200% và chỉ chặn tap sau khi xác định là drag, không capture mọi pointerdown.

## Budgets và ownership

Encoded source PNG có hard cap64MiB, tách upload cap5MiB: ảnh backend chuẩn hóa có thể lớn hơn
input nén. Budget thực mỗi request là `min(64MiB, maxHeap/16)`, dành chỗ cho hai readers,
byte buffers, UI và sampled bitmaps. Ví dụ heap128MiB → cap8MiB, heap256MiB → cap16MiB.
Ảnh vượt budget thiết bị được báo lỗi; không coi hard cap64MiB là cam kết mọi thiết bị đọc
được ảnh64MiB. Đây là client policy, không đổi giới hạn backend.

Frame tối đa16Mpixel, preview cạnh tối đa2048 qua power-of-two sampling. Decode kiểm PNG
signature/chunk framing/CRC, bounds khớp frame, MIME và cap trước publication. Request có
15s deadline; ViewModel cũng giới hạn15s cho toàn load. Caller timeout/cancel không chứng minh
socket/provider đã dừng: tối đa hai slots process-wide tính cả asynchronous disconnect và
cleanup. Không trả slot sớm hoặc tạo waiting queue không giới hạn. Khi capacity hết, fail
rõ ràng; không tự retry hoặc hứa forcibly dừng native decode.

GET chỉ tới `/api/v1/documents/{validated-id}/image` trên backend đã kiểm destination bằng
lease. Chỉ gửi current cookie, `Accept: image/png`, `Accept-Encoding: identity`; không theo
`image_url`/redirect. Tắt URL cache; kiểm MIME/content encoding/declared và actual length,
reject truncated/empty/oversize responses. Current401 invalidates session; late401 từ lease
cũ không xóa phiên mới. Không log cookies, response bytes, user IDs hoặc OCR text.

## Kiểm tra tái lập

Nền JDK/SDK/Gradle và lệnh chung theo [Android README](../README.md). Từ `android/`:

```sh
./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest
```

Bộ JVM `vn.edu.docintel.android.source.*` kiểm limits, geometry/DTO, reader close/zero-read,
HTTP fake connections và **host JVM TCP** chunked/truncation/redirect, stale401, deadlines,
capacity/cleanup, cancellation delivery, ViewModel và synchronous UI privacy gates.
Host JVM TCP không phải Android TCP.

Từ repository root, dùng Python environment backend đã cài và checkout sạch; runtime mới
phải chưa tồn tại. Fixture backend chỉ seed hai PNG synthetic đỏ/xanh, queued runs và account
kiểm thử; **không chạy OCR**, không dùng DB/tài khoản thật:

```sh
PYTHONPATH=backend/src:pipeline/src:backend/tests python backend/tests/android_source_server.py --runtime /tmp/docintel-source-proof-new --port 18185
```

Sau khi cài hai debug APK lên emulator riêng, chạy:

```sh
adb -s '<task-emulator>' shell am instrument -w -r -e package vn.edu.docintel.android.source vn.edu.docintel.android.test/vn.edu.docintel.android.acceptance.AcceptanceTestRunner
```

Có thể đổi `sourceProofBaseUrl` qua instrumentation argument; default
`http://10.0.2.2:18185` theo debug loopback policy. Không mở LAN hoặc nới TLS/CSRF để test.
Ba decoder controls và hai Android JsonReader wire controls là dữ liệu controlled; hai
`NativeSourceProofTest` gọi Android TCP → FastAPI/session/SQLite thật, kiểm SHA/frame/pixel,
foreign404 và stale lease. Chúng không là picker/gesture/full OCR workflow acceptance.

Giữ stdout/failed attempts/raw evidence ngoài Git, phân biệt compile/JVM/native. Bàn giao
phải ghi source SHA, tool versions, API/ABI, commands, kết quả thật và phần chưa chạy. Dừng
đúng backend/AVD của task; không đổi AVD/settings của người khác.

## Review correction R192-01 — 19/12/2026

rememberSourceState không map retained document khi phiên/backend chưa xác minh và dùng
sourceContextOrNull để chặn backend rỗng trước constructor SourceContext nghiêm ngặt. Context
không hợp lệ trả state rỗng và clear binding/image RAM cũ, không mở gateway hoặc request. Có
JVM và actual Compose seam regressions cho retained target/image và release-default settings;
đây vẫn là data seam, chưa phải viewer #188/#189 hoặc release APK acceptance.
