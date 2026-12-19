# Bộ lọc thư viện Android — #183

Kế thừa [thư viện #182](document-library.md). Nhóm Loại tài liệu và Trạng thái OCR gửi
`document_type`/`status` vào GET `/api/v1/documents`. Tất cả tương ứng bỏ tham số; có thể kết
hợp hai nhóm. Không tìm tên tệp hoặc lọc riêng items của trang đang xem.

## Hành vi và giới hạn

- Đổi bộ lọc về offset0; next/previous và total giữ cùng `PageRequest` gồm cả filters.
  Cả queued/running/succeeded/failed/unavailable dùng giá trị contract cố định, không nhận query tùy ý.
- Refresh là GET thủ công, giữ filters. Nếu trang cuối rỗng vì total giảm, đọc thêm tối đa một
  offset hợp lệ. Nếu tiếp tục bất nhất, dừng và yêu cầu người dùng tải lại từ offset0; không loop.
- Empty có nhãn riêng và nút Bỏ bộ lọc. Lỗi đọc giữ lựa chọn, nút Làm mới danh sách là retry.
  Không tự retry GET hoặc logout vì503;401/stale session đi theo session coordinator hiện hành.
- Khi đổi nhanh, page cũ bị ẩn ngay, request generation và session lease chặn old page/error.
  Parser từ chối cả response nếu có row không khớp filters, không âm thầm giấu row hay sửa total.
- Lọc/refresh không đổi selected review, draft, revision, export ticket hoặc khởi động OCR.
  Dirty/busy/comparison/export/upload guards vẫn chặn mở tài liệu khác. Chip vẫn cho đổi truy vấn
  trong lúc list loading; bị khóa lúc mở detail hoặc PAUSED.
- Query/page chỉ RAM. Cùng owner/backend qua STOP/recreation giữ query và đọc lại khi RESUMED.
  Logout/đổi owner/backend clear filters/data; gate đồng bộ ẩn dữ liệu trước effect. Không lưu
  filters/rows vào preferences, SavedState hoặc disk cache.
- Nhóm chip cuộn ngang cho màn hẹp; outer app vẫn cuộn dọc. Chưa nghiệm thu TalkBack/API24.

## Kiểm chứng tái lập

Build/lint/JVM theo [README](../README.md). JVM documents tests kiểm query, transport,
server-row validation, filter generations, manual error retry, same-owner/owner/backend changes
và bounded repair kể cả khi filters đang active. Android JsonReader/controlled Compose tests
không được gọi là native backend acceptance.

Từ root, Python environment backend đã cài, runtime mới chưa tồn tại:

```sh
PYTHONPATH=backend/src:pipeline/src:backend/tests python backend/tests/android_filter_server.py --runtime /tmp/docintel-filter-proof-new --port 18182
```

Fixture loopback **chỉ tests** kế thừa11alpha/1beta synthetic của #182, không worker/OCR.
Tài liệu succeeded duy nhất nằm ngoài trang đầu của truy vấn không lọc; amount0/revision3 là
seed controlled. `/__filters/state` ghi query/result không cookie/user ID. POST controls
`fail`, `hold`, `release`, `reset`, `shrink`, `restore` chỉ điều khiển fixture, không có trong
production API/APK. Hold tối đa10s; shrink chuyển mười extras giữa hai owner synthetic rồi
restore, không xóa document/run/review/event. Không gọi đó là thay đổi dữ liệu sản phẩm.

Cài hai debug APK lên emulator riêng theo README rồi chạy:

```sh
adb -s '<task-emulator>' shell am instrument -w -r -e package vn.edu.docintel.android.documents vn.edu.docintel.android.test/vn.edu.docintel.android.acceptance.AcceptanceTestRunner
```

Default `libraryProofBaseUrl=http://10.0.2.2:18182`, có thể override instrumentation argument.
NativeFilterProofTest dùng Android TCP/auth/SQLite cho đủ status/type/combined/global match.
Sáu NativeFilter* UI classes kiểm page reset/empty/clear, dirty draft,503/manual retry, held
old response, bounded repair/refresh và recreation/owner/logout. Fault là kiểm soát synthetic,
không chứng minh mọi mất mạng vật lý. Helpers cuộn hàng chip vào viewport theo chiều dọc trước
khi cuộn ngang và bấm; không dùng semantic click để bỏ qua hit target.

So `/__library/stats` trước/sau: số document/run/revision/event và document writes không tăng;
`ocr_executed=false`. Không suy native OCR/accuracy/full upload-export/real-device từ kết quả này.
Raw logs/APK/AVD/runtime ngoàiGit. Reviewer độc lập và CI Product/Android đúng head vẫn cần thiết.
