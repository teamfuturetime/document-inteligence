# R107-01 — deadline/cancel khi đọc URI upload

congtri2103 có Codex hỗ trợ. Finding của Tuấn tại
[PR107](https://github.com/teamfuturetime/document-inteligence/pull/107#discussion_r4809083907).
Source kiểm chứng Git-clean `42860be6d0a372d4a0413fdd23f9df66c9240ff7`:
fix29a7253 và resource regressions42860be. [Receipt/hashes](../evidence/android-uri-deadline-2026-12-05.json).

## Red và correction

Trên c5adaf8 chỉ thêm native regression: login thật, đọc snapshot PNG synthetic, bắt đầu
production UploadViewModel/AndroidUploadGateway/UploadInput với deadline1500ms rồi giữ
ContentProvider.openFile. Observer đợi thêm3000ms khi provider vẫn held: expected TIMEOUT,
actual UPLOADING/busy. Test FAIL tại assertion đó, không phải setup/timeout của backend.
Cuối test luôn release gate. Bản test sau đó thêm drain cleanup, không đổi expected behavior.

UploadInput giờ tự chạy acquisition/MIME/query/typed-open/read trong worker có ownership.
Caller suspend bằng cancellable continuation và không join worker bị kẹt; bỏ withContext(IO)
bao quanh input stage ở gateway. Deadline vẫn120s mặc định, không tăng để che lỗi.

- Hai slot cho toàn process, kể cả canceled work và cleanup chưa xong; không tạo executor
  mới khi retry hay khi tạo gateway. Mỗi pool read/signal/close có2threads/queue2.
- Dùng unstable ContentProviderClient đồng bộ để metadata không sinh async MIME work nằm
  ngoài boundary. Chỉ content URI; query/typed-open nhận CancellationSignal. Cursor/client/
  asset descriptor/stream được sở hữu và close-once, kể cả handle trả về sau cancellation.
- Signal.cancel có thể gọi remote listener; signal và close ở hai pool riêng ngoài main.
  Slot chỉ được trả khi worker và mọi cleanup participant kết thúc. Cancel sau khi worker
  đã retire không được tăng lại participant hoặc release slot lần hai.
- Worker chỉ trả bytes, không gọi HTTP. Cancel/late completion xóa payload client sở hữu;
  prompt-cancel khi dispatcher chưa nhận bytes cũng xóa payload. Không khẳng định xóa mọi
  bản sao nội bộ của platform/ByteArrayOutputStream khỏi heap.
- MIME/signature/actual5MiB/size/digest và permission vẫn được kiểm; optional query metadata
  không hỗ trợ vẫn được phép, nhưng SecurityException không bị bỏ qua. Saturation báo input
  unreadable, không xếp thêm work hay tự retry POST.

Backend production/contracts/auth/model/pipeline không đổi; R106-01 giữ nguyên và đã được
Tuấn approve riêng. Lease/key/epoch và kiểm trước/sau HTTP không đổi.

## Validation

Clean build/lint debug và unsigned release PASS; **43JVM/71native,0failures/errors/skips**.
11focused native cases PASS;8portableJava8 groups với assertions/strict javac PASS.
Full native suite giữ upload/Tesseract/status, idempotency và owner/session regressions.

Native deadline regression từ RED sang GREEN khi provider vẫn held, production state
ERROR/TIMEOUT/busy=false và document count không đổi cả sau release + worker retirement.
Đây là production ViewModel state trên main với real provider/TCP/backend; không nhận là
một ca thao tác nút Cancel/clock bằng tay trên Compose UI.

Fault provider kiểm MIME/query/open/pipe read timeout; query/typed-open nhận cancellation;
Cancel trên main <250ms; pipe reader đóng khi writer còn mở; hai hostile MIME reads vẫn
chiếm slot và năm readers/retries mới fail bounded; sau release có thể đọc lại.
Late pipe descriptor trả sau cancellation cũng được đóng trước retirement.
Controlled owned-work tests giữ close hoặc CancellationSignal listener để chứng minh caller
vẫn hủy được, signal không chặn handle closure, slot giữ trong cleanup và late bytes được xóa.

Release compiled cleartext=false; INTERNET có mặt, không broad-storage permissions hoặc
test provider/image/control routes/credentials trong main APK. Receipt ghi APK/source/log hashes.
SDK/cache/AVD/DB/models/raw logs không commit. Môi trường AOSP API36 ARM64/macOS/Oracle21.0.1;
CI vẫn pin Temurin21.0.10 và chỉ compile instrumentation.

Các attempt đầu giữ trong logs: fault provider chưa override typed-open cancellation nên
signal oracle chưa đúng; resolver MIME async path cũng chưa giữ được remote work trong bound.
Đã sửa callback test và chuyển production sang synchronous provider client, không bỏ assertions,
thêm arbitrary sleep hoặc hạ lint/CI gates. Red R107-01 gốc vẫn được giữ riêng.

## Semantics và giới hạn

Provider không hợp tác có thể tiếp tục chạy sau khi UI timeout. Không force-kill provider hoặc
giả đã đóng được syscall chưa trả: giữ tối đa2reads/cleanup trong quarantine đến khi kết thúc;
new reads fail an toàn khi hết slot. Preview reader của97 không bị đổi trong correction này.

Ca timeout trước POST ở đây kiểm chứng không tạo document. Nhãn TIMEOUT nói chung không
chứng minh server đã/chưa nhận write: unknown ACK vẫn chỉ explicit retry cùng operation/key/
lease/input, đã có document ID thì resume GET; không tự replay khi đổi owner. Không dùng
provider cancellation để khẳng định worker OCR trên server đã dừng.

Tuấn cần re-review actual head107;108 phải nhận correction và kiểm riêng.100 vẫn chờ99 UI,
không dùng API tests thay UI acceptance. CI exact-new-head, independent review/Leader acceptance
vẫn theo PR; không tự resolve/approve/merge/close. Không real-device/API24/HTTPS/signing hoặc
OCR quality/holdout/candidate claim. Historical552backend/Python không phải rerun mới ở đây.

Nguồn thiết kế: [ContentProviderClient synchronous getType](https://android.googlesource.com/platform/frameworks/base/+/HEAD/core/java/android/content/ContentProviderClient.java#220),
[ContentResolver MIME async callback](https://android.googlesource.com/platform/frameworks/base/+/HEAD/core/java/android/content/ContentResolver.java#937),
[CancellationSignal callbacks](https://android.googlesource.com/platform/frameworks/base/+/master/core/java/android/os/CancellationSignal.java#72),
[prompt-cancellation resource handoff](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/-cancellable-continuation/resume.html).
