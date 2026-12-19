# Thư viện tài liệu Android — #182

App có thể đọc lại tài liệu đã có trên backend sau khi xác minh phiên, không cần upload lại.
Danh sách dùng `GET /api/v1/documents?limit=10&offset=...`; mở dòng gọi GET latest detail.
Không thêm endpoint, auth profile, permission hoặc database của client. Chưa có search/filter
trong lát cắt #182; phần bổ sung hiện hành nằm ở [bộ lọc #183](document-filters.md).

## Thao tác

Sau đăng nhập, phần **Tài liệu đã lưu** hiển thị tên tệp Unicode, loại, trạng thái OCR/review,
tổng số, Trang trước/Trang sau và Làm mới. Loading, empty và lỗi được phân biệt. Trang rỗng
sau thay đổi dữ liệu được #183 sửa offset bằng tối đa một GET bổ sung; nếu vẫn bất nhất thì cần retry chủ động. Không lọc riêng một trang rồi
báo như kết quả tìm kiếm toàn thư viện.

Bấm Mở tài liệu đọc latest detail trước khi đổi review target. Trang danh sách chỉ là metadata,
không phải quyền sửa hoặc bằng chứng bản đã confirmed. Queued/running hiển thị chưa xong OCR;
failed/unavailable không mở form review. Tải lại tài liệu là GET thủ công, không upload/chạy OCR
lại. Với succeeded, ReviewWorkspace hiện hành đọc persisted review và giữ null/CAS/confirm/export.

Đổi trang hoặc làm mới danh sách giữ nguyên review đang mở. Khi có chỉnh sửa chưa lưu,
Back, mở tài liệu khác, quay về ảnh, đổi hoặc bỏ ảnh đều yêu cầu quyết định (#191).
**Tiếp tục sửa** hoặc đóng hộp thoại giữ bản nháp. Muốn lưu, quay lại biểu mẫu và chọn
**Lưu**. **Bỏ chỉnh sửa và tiếp tục** bỏ bản nháp trong RAM trước khi thực hiện thao tác
một lần. Nếu sau đó hủy picker hoặc GET thất bại, bản nháp đã bỏ không được khôi phục.

Khi có bản nháp, tải lại detail và mở lại chính dòng đang chọn vẫn bị khóa. Các khóa khi
đang xử lý, chờ đối chiếu, upload, reprocess hoặc chờ export luôn được ưu tiên. Xoay màn hình
hủy yêu cầu đang chờ, giữ draft trong cùng phiên. Logout, 401 và đổi owner/backend hủy yêu
cầu và tách dữ liệu cũ. Không ghi draft hoặc ý định điều hướng xuống disk.

Trong khi GET mở detail đang chạy, form
review được ẩn để không nhận keystroke cũ giữa ACK và đổi target; guard cũng được kiểm lại sau GET.

Khi đang review tài liệu thư viện, picker/upload bị khóa. Dùng **Quay về ảnh đang chọn hoặc chọn
ảnh mới** sau khi xử lý bản sửa/thao tác đang chờ. Các default parameters giữ hành vi gọi cũ của
UploadWorkspace/ImageSelectionPanel/ReviewWorkspace cho consumer khác. Cancel upload vẫn có thể
hủy thao tác đang chạy; không tự gửi lại write.

## Session, state và lifecycle

- `PageRequest`, `LibrarySummary`, `LibraryPage` kiểm limit/offset/echo/total, IDs/digest,
  state/type/origin, nullable review status và duplicate rows. Collections trả ra immutable.
- `LibraryJson` dùng lại strict bounded ProductJson reader:2MiB, UTF-8 nghiêm, depth48,
  node budget100000, reject duplicate keys/trailing JSON. Không tạo parser khác permissive hơn.
- `LibraryHttp` là GET-only wrapper của JSON transport đã có. Destination/lease/cookie,
  MIME/size/deadline, no-cache/no-redirect và401 semantics được kế thừa. `LibraryRepository`
  fetch và parse ngoài main qua bounded ReviewIo, wipe encoded bytes kể cả khi lỗi/cancel.
- Detail có thể có run mới hơn row; document ID/input digest/type/origin phải giữ. Latest-run
  validation tiếp tục từ ProductJson; không gán snapshot cũ cho run mới.
- `LibraryViewModel` có context ownerRevision/backend và generations riêng cho list/detail.
  Old page/detail/error không ghi đè owner mới; timeout/error yêu cầu retry GET chủ động.
- `rememberLibraryState` gate đồng bộ verified owner/backend/RESUMED trước render, không đợi
  effect clear mới ẩn dữ liệu. Owner/backend/logout clear dữ liệu và request. Không SavedState,
  preferences/disk cache cho rows/detail/credentials.
- Cùng owner khi Activity STOP/recreation: page bị ẩn và request hủy; selected identity/detail
  chỉ giữ trong RAM để ReviewWorkspace pause thay vì xóa draft/export ticket. Hàm
  `retainedLibraryDocument` chỉ cấp target cho coordinator ReviewWorkspace có gate riêng,
  không dùng nó để render filename/nội dung khi UI chưa verified/resumed. Resume đọc lại page;
  draft/compare/export tiếp tục theo rules hiện hành, không replay save/confirm/export.
- `ReviewViewModel.hasPendingExport` quan sát được qua Compose và sống đúng lifecycle ticket;
  callback cancel/owner change/consumption xóa ticket. Navigation không được chiếm context đó.

## Kiểm chứng tái lập

Theo toolchain/setup trong [Android README](../README.md), từ `android/`:

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug :app:testDebugUnitTest
```

JVM package `vn.edu.docintel.android.documents.*` kiểm paging/summary/page, transport,
repository ngoài main và byte disposal, context/race/manual retry, detail navigation guard,
export ticket và synchronous privacy gate. Refactor ProductJson có Android JsonReader regression.

Từ root, dùng Python environment backend đã cài và runtime mới chưa tồn tại:

```sh
PYTHONPATH=backend/src:pipeline/src:backend/tests python backend/tests/android_library_server.py --runtime /tmp/docintel-library-proof-new --port 18182
```

Fixture **chỉ cho tests**, bind127.0.0.1: seed11alpha/1beta synthetic PNG và một persisted
confirmed revision3 có amount0. Predictions/review được khai báo controlled, confidence unknown,
metadata `ocr_executed=false`; **không chạy OCR** hoặc dùng dữ liệu/DB thật. `/__library/stats`
chỉ có trong fixture để so document/run/revision/event counts và document writes trước/sau.
Không mang route/helper này vào production app.

Cài hai debug APK lên emulator riêng rồi chạy:

```sh
adb -s '<task-emulator>' shell am instrument -w -r -e package vn.edu.docintel.android.documents vn.edu.docintel.android.test/vn.edu.docintel.android.acceptance.AcceptanceTestRunner
```

Có thể truyền `libraryProofBaseUrl`; default debug emulator `http://10.0.2.2:18182`.
Không nới TLS/CSRF hoặc mở LAN để test. ProductObjectReaderTest/LibraryJsonTest và
LibraryPanelTest là controlled wire/Compose. NativeLibraryProofTest gọi Android TCP/auth/SQLite
thật. NativeLibraryUiTest đi app shell→hai trang→confirmed review→edit/recreate, owner switch
và queued-readonly, đối chiếu không có document write. Đây không phải native OCR/whole-app,
API24, TalkBack hoặc real-device acceptance. Compile instrumentation khác native execution.

Kiểm Python fixture và regression theo AGENTS; raw logs/failed attempts/APK/AVD/DB ngoàiGit.
Ghi source SHA/environment/commands/pending thật. Reviewer Tuấn/tuanqtb123-creator review
độc lập, CI Product/Android đúng head; không self-approve/merge hoặc đóng issue chỉ vì local PASS.

Phần [reprocess #186](document-reprocess.md) tạo run mới bằng expected_run_id sau xác nhận;
navigation bị khóa khi đang chờ/cần đối chiếu và review dùng target của run mới.

Phần [history #184](document-history.md) bổ sung panel metadata chỉ đọc cho selected document;
mở/đóng/refresh history giữ nguyên bản review và navigation guards của thư viện.

## Review correction R194-01 — 19/12/2026

Backend rỗng/whitespace (kể cả defaults release) là `LibraryOwner` chưa cấu hình, không phải
context có thể bind gateway. AppShell và rememberLibraryState có thể dựng key này để giữ UI
cấu hình sống; bind/visibility/retained-target gates từ chối nó và clear dữ liệu cũ. Không nới
BackendEndpoint/TLS hoặc tự gửi request. Regression gồm debug UI xóa backend với/không có
confirmed document và controlled release-default composition trong debug host; chưa chạy release APK.
