# Lịch sử tài liệu Android — #184

Panel **Lịch sử tài liệu** của document hiện tại chỉ đọc `GET /api/v1/documents/{id}/history`.
Mở/đóng/Tải lại lịch sử không lưu review, tạo event, export hoặc chạy OCR. Run cũ chỉ có metadata,
không có thao tác sửa/rollback. Dùng cùng [thư viện #182](document-library.md) và session hiện hành.

## Hiển thị và context

- Runs: run ID, trạng thái, created/finished khi có; events: nhãn action, thời gian, run ID,
  revision khi có. Timestamp giữ timezone và phần thập phân từ backend; `Z` hiện là UTC.
  Timestamp thiếu timezone hoặc ngày/giờ không hợp lệ bị từ chối, không suy giờ địa phương.
- Dấu mới nhất dùng `latest_run_id` từ detail đang mở, không suy từ thứ tự/created_at của history.
  GET history không cập nhật latest detail; UI ghi rõ nguồn của dấu. Muốn đổi detail dùng thao tác
  tải lại tài liệu qua navigation/review guards hiện có.
- Action OCR hiện hành: `processed` → **Đã xử lý OCR xong**, `processing_failed` →
  **Xử lý OCR thất bại**, `interrupted` → **Xử lý OCR bị gián đoạn**. Action chưa biết
  dùng nhãn cố định **Thao tác khác**, không phản chiếu raw action/changes.
  DTO chỉ giữ metadata; không giữ prediction fields/spans/provider metadata/changes. Diagnostic
  `toString` che identity/content. Không log response, tên tệp, cookie hoặc dữ liệu review.
- Parser dùng strict ProductJson reader:2MiB, depth48/node100000, UTF-8/duplicate/trailing checks.
  Giới hạn client200runs/1000events; quá giới hạn hiện lỗi đọc rõ ràng, không hiển thị kết quả cụt.
  UI render từng10runs/20events với Xem thêm, tránh compose toàn history cùng lúc. Chưa có paging API.
- Mặc định đóng, chỉ GET khi người dùng mở. Refresh lỗi cần bấm chủ động; không retry tự động.
  Cùng owner/backend đổi document khi panel mở sẽ GET context mới; dữ liệu cũ ẩn ngay, late
  response/error bị bỏ. Đổi owner/backend/logout đóng panel, bỏ metadata; không tự mở lại.
- STOP/recreation hủy request và ẩn snapshot. Cùng owner/target khi resume chỉ đọc lại nếu panel
  đang mở; panel đóng không phát sinh history GET. Không SavedState/preferences/cache cho history.
  Gate render verified+RESUMED+owner/backend+document/run/input chạy trước effects.
- HistoryViewModel không giữ ReviewViewModel/write gateway. Có thể xem history khi draft dirty;
  mở tài liệu khác vẫn qua guards #182. Lịch sử không bỏ/sửa draft hoặc export ticket.

## Kiểm chứng tái lập

Build/lint/JVM theo [Android README](../README.md). Từ root, Python backend environment đã cài,
runtime mới chưa tồn tại:

```sh
PYTHONPATH=backend/src:pipeline/src:backend/tests python backend/tests/android_history_fault_server.py --runtime /tmp/docintel-history-proof-new --port 18182
```

Fixture **chỉ tests**, bind127.0.0.1:11alpha/1beta synthetic, hai runs cho confirmed document,
review revision2/3 và4seeded events review_saved/confirmed/exported/unknown. Run đứng đầu theo
thời gian cố tình khác latest ID để kiểm UI. Predictions/review/events được **seed controlled**,
confidence unknown/`ocr_executed=false`; không worker/OCR hoặc write/export workflow proof.
`/__library/stats` đối chiếu document/run/revision/event/write trước/sau. `/__history/state` và
POST controls fail/hold/release/empty/reset chỉ cho fixture, không production API/APK. Hold tối
đa10s;503/empty/held response là injection, không là chứng minh mất mạng vật lý.

Cài hai debug APK trên emulator riêng rồi chạy package history và library theo README:

```sh
adb -s '<task-emulator>' shell am instrument -w -r -e package vn.edu.docintel.android.history vn.edu.docintel.android.test/vn.edu.docintel.android.acceptance.AcceptanceTestRunner
```

Default `libraryProofBaseUrl=http://10.0.2.2:18182`, có thể truyền instrumentation argument.
HistoryPanelTest/HistoryJsonTest là controlled Compose/Android reader; NativeHistoryProofTest
so metadata với backend TCP/auth/SQLite thật và404/stale lease. NativeHistoryUiTest giữ dirty
amount25/revision3 qua open/refresh/close; IsolationTest đổi document/owner khi response held;
RecoveryTest kiểm503/manual retry/controlled empty/recreation. Các thao tác app không tăng stats.
Không nhận đó là native OCR, API24/real-device/TalkBack/full upload-export hoặc quality benchmark.

Raw logs/APK/AVD/runtime ngoàiGit. PR phụ thuộc #182, CI exact-head và Tuấn review độc lập trước
khi tích hợp; không tự approve/merge/đóng issue. Filters #183 và reprocess #186 là sibling PR riêng.
