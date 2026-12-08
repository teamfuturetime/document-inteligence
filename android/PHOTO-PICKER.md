# Photo Picker và handoff #98

Issue [#97](https://github.com/teamfuturetime/document-inteligence/issues/97), phụ thuộc bootstrap
[#103](https://github.com/teamfuturetime/document-inteligence/pull/103). Chỉ chọn/kiểm/preview ảnh;
không session, upload, status polling hoặc OCR. Backend [contracts](../contracts/README.md) vẫn là nguồn chuẩn.

## Luồng chọn và trust boundaries

`PickVisualMedia(ImageOnly)` dùng AndroidX Activity1.12.1. Hệ thống có thể hiển thị các định dạng
ảnh khác; app chỉ nhận PNG/JPEG sau khi đọc nội dung. AndroidX chọn picker/fallback phù hợp OS;
API24 fallback là khả năng của thư viện, chưa phải bằng chứng đã chạy trên Android7.
Không có broad-storage permission, filesystem-path conversion hoặc network permission.

`ContentMetadataReader` chỉ nhận `content://`; displayName optional, bỏ control characters và
path prefix, giới hạn120ký tự. Advertised size không dùng để admission. MIME thiếu được xác minh
bằng signature; MIME được khai báo nhưng sai/mismatch bị từ chối. `getType()` không chứng minh
quyền đọc; permission được kiểm khi query/open/read thực tế.

Reader peek8bytes trước khi cấp phát payload, sau đó đọc tối đa5MiB+1 để phát hiện vượt cap.
Streams/cursors đóng bằng `use`. Payload đầy đủ chỉ tồn tại tạm trong IO reader phục vụ digest/decode,
không lưu trong ViewModel. Không log URI, displayName, bytes hoặc message gốc từ provider.
Lỗi security/IO/provider trả mã và thông báo tĩnh để người dùng chọn lại.

PNG kiểm chunk framing/CRC/IEND; JPEG kiểm signature/tail và Android decode. Decoder đọc bounds trước,
giới hạn16Mpixel, power-of-two sampling để cạnh preview không quá1024px, ARGB8888 rồi EXIF flip/rotation.
Preview không phải ảnh đầy đủ để upload. Đây là giới hạn client hiện tại theo backend default
5,242,880bytes/16,000,000pixels; server admission vẫn có thẩm quyền, không ngầm đổi backend config.

## State và vòng đời

`SelectionMachine` có Empty/Reading/Ready/Failed và generation token. Cancel picker không đổi
selection; replace xóa preview cũ trước khi đọc; clear vô hiệu hóa read đang chờ. ViewModel chạy IO
ngoài main thread, cancel job cũ và không nhận kết quả của generation trước.

ViewModel sống qua rotation/Activity recreation, kể cả read đang held. ON_RESUME reopen Ready URI
để kiểm lại quyền/nội dung; không restart read đang chạy. Lỗi quyền bỏ preview và yêu cầu chọn lại.
Process death khởi tạo Empty: không lưu bitmap/URI vào Bundle/SavedState, không persist URI grant,
không cache ảnh vào disk và không hứa URI truy cập vĩnh viễn. Provider có thể block trong lời gọi
Android; cancellation có checkpoint khi stream tiến triển, không hứa cưỡng bức dừng provider bị treo.
UI và generation guard vẫn cho phép bỏ/chọn lại mà không nhận late result.

## Proposed selected-input contract

**PROPOSED / PENDING AGREEMENT với `congtri2103`**, không suy im lặng là chấp thuận.
Trao đổi tại [Discussion #102](https://github.com/teamfuturetime/document-inteligence/discussions/102#discussioncomment-20129067).

`selection.SelectedImage`: read-only `uri: Uri`, `mimeType: String`, `displayName: String?`,
`sizeBytes: Long` (actual), `sha256: String` của cùng snapshot bytes đã kiểm. Constructor/copy internal;
`toString` chỉ trả MIME/size. URI là Android transport handle, không phải backend ID hoặc upload payload.
`ImagePreview` giữ bitmap sampled ở UI; #98 chỉ dùng `SelectedImage`, không nén/upload bitmap preview.

| Trách nhiệm #97 | Trách nhiệm #98 |
|---|---|
| Picker, MIME/signature/size/pixel checks, preview, selection state | Session-aware raw upload, idempotency, status polling |
| Mở/đóng stream inspection/preview | Mỗi upload/retry tự reopen qua ContentResolver và đóng stream |
| Actual size + digest của snapshot | Revalidate URI permission, MIME, actual cap/digest; nội dung đổi thì yêu cầu xác nhận/chọn lại |
| Clear/replace/cancel và permission recovery | Bind selected input/operation với session owner; clear khi đổi owner, không replay write |
| Không persist grant hoặc encoded bytes | Không mặc định retry có URI quyền vĩnh viễn; không gửi URI string thay rawbytes |

Không tự cache ảnh cho background upload; nếu cần lifetime khác phải thống nhất scope/privacy riêng.
Backend nhận raw PNG/JPEG theo OpenAPI, không mặc định multipart. Chưa có upload integration trong97.

## Evidence phải phân biệt

JVM tests kiểm pure rules/state/stream caps. Instrumented reader tests dùng provider synthetic trong
**test APK**, không đóng gói vào app; private provider chứng minh cross-UID denial. ViewModel tests dùng
controlled source để giữ read và đo stale result; Compose tests dùng controlled provider để kiểm preview,
clear/replace/error, rotation và recreation. Không gọi các tests này là proof system picker thật.

System picker phải kiểm riêng bằng ảnh synthetic qua MediaStore: mở/cancel/chọn PNG/chọn JPEG,
replace/clear và process restart. Ghi SHA, OS/API/ABI, command, hierarchy/screenshot và kết quả thật
ở runtime/PR. Android CI hiện build/lint/JVM/compile androidTest; không chạy emulator.
Không claim real-device, toàn bộ API24+, screen-reader/WCAG hoặc backend/OCR E2E conformance.

Nguồn: [Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker),
[EXIF orientation](https://developer.android.com/reference/androidx/exifinterface/media/ExifInterface#getRotationDegrees()),
[bitmap sampling](https://developer.android.com/topic/performance/graphics/load-bitmap).
