# Chạy OCR lại tài liệu Android — #186

Chọn document đã lưu trong [thư viện #182](document-library.md), rồi dùng **Chuẩn bị chạy OCR lại**.
Luồng dùng ảnh đã lưu trên backend, không phụ thuộc URI picker hoặc upload lại bytes. Chưa tích hợp
nút này vào kết quả upload chưa được mở qua thư viện; không có camera/PDF/background/on-device OCR.

## Xác nhận, polling và recovery

1. Cần phiên verified, backend ready/ocrReady/tesseract/session, schema loại tài liệu@1.0.0 và
   capabilities ocr/extraction/persistence implemented. BackendProbe giữ các giá trị server trước
   đây đã parse nhưng bỏ qua; upload/session cũ giữ defaults. Không suy readiness từ health200.
2. Prepare chỉ GET: probe mới và latest persisted detail. Nếu run đổi hoặc còn pending, hiển thị
   đối chiếu thay vì ticket. Nếu terminal/khớp, dialog ghi expected run từ GET vừa đọc. Dismiss
   không gửi POST. Dirty/busy/comparison/export pending/upload busy chặn prepare/confirm/adopt.
3. Confirm kiểm guard lại, repository probe admission mới rồi gửi đúng một JSON
   `POST /api/v1/documents/{id}/runs` với `expected_run_id`. Cookie/CSRF/Origin theo session hiện tại,
   fixed-length body, no redirect/retry. Endpoint này **không có upload idempotency-key semantics**.
4. Chỉ chấp nhận HTTP202 với latest detail hợp lệ, cùng document/digest/type/origin và run mới.
   202 không đồng nghĩa succeeded. Poll GET theo document mỗi1s, tối đa120s cho submit+poll;
   mỗi HTTP15s, prepare/comparison15s. Fetch/parse dùng bounded ReviewIo, wipe encoded bytes.
5. 409 đọc latest một lần rồi chờ người dùng **Chuyển sang bản hiện tại**. Không tự POST lại.
   Unknown ACK/timeout/cancel sau khi gửi chỉ cho **Đọc lại trạng thái** để đối chiếu. GET recovery
   không cần OCR provider ready. Kể cả latest vẫn là run cũ cũng cần quyết định, không suy POST
   đã thất bại. Lỗi GET sau ACK202 giữ recovery và run đã biết, không coi như POST bị từ chối.
6. Adopt là quyết định chuyển target; nếu pending chỉ theo dõi bằng GET, nếu terminal hiển thị
   succeeded/failed/unavailable đúng trạng thái. Một chu kỳ OCR tiếp theo cần prepare và confirm
   mới với latest hiện tại; không dùng lại ticket hay tự replay từ lỗi/lifecycle.

## Review, navigation và lifecycle

- Khi chuẩn bị/gửi/theo dõi/cần đối chiếu, library/picker/context navigation bị khóa; ReviewWorkspace
  tạm dừng reads và ẩn form cũ. Điều này tránh revalidate run cũ tạo comparison khác chặn recovery.
  Tham số readsEnabled mặc địnhtrue giữ consumer cũ; giữ `key` theo owner/document/run/input để
  reset focus/navigation khi đổi target. Bộ lọc vẫn truy vấn danh sách mà không đổi selected target.
- History và Review dùng cùng target hiệu lực, gồm run mới sau ACK/adopt. History đang mở đọc lại
  khi target đổi; snapshot có thể được lấy lúc run mới còn pending. Sau completion dùng **Tải lại
  lịch sử** để đọc event/trạng thái mới, không tự poll history hoặc tạo thêm POST OCR.
- Kết quả run mới cấp target mới cho review và status panel. Old draft/review/export ticket không
  chuyển sang run mới; succeeded mới đọc persisted review của chính nó. New draft chưa confirmed
  không có quyền export. Backend giữ nguyên run/revision/history cũ.
- Reprocess result chỉ RAM, ràng owner/backend/selected document+run+digest/type/origin. Gate render
  verified+RESUMED+binding chạy trước effects; owner/backend/source đổi clear và bỏ late result.
- STOP/recreation hủy việc đang chờ. Dialog chưa gửi bị dismiss; submitting/polling/recovery cần
  GET thủ công khi quay lại, không POST bổ sung. Ngừng chờ chỉ dừng client, không hủy OCR server.
- Completed result giữ identity trong RAM qua STOP cho coordinator ReviewWorkspace có gate riêng,
  để draft/export của run mới không bị retarget về run cũ. Không render trực tiếp retained data khi
  unverified/background. New-run draft qua recreation giữ run/revision, không tự save/export/POST.
- Không cache disk/SavedState/credentials; diagnostics che identity/content. Không production backend,
  domain/OpenAPI/permissions/toolchain/signing thay đổi. ReviewHttp thêm expectedStatus mặc định200;
  chỉ caller POST được yêu cầu202, các consumer review/library cũ giữ behavior.

## Kiểm chứng tái lập và phạm vi controlled

Build/lint/JVM theo [README](../README.md). Từ root, Python environment backend đã cài, runtime mới:

```sh
PYTHONPATH=backend/src:pipeline/src:backend/tests python backend/tests/android_reprocess_server.py --runtime /tmp/docintel-reprocess-proof-new --port 18182 --controlled-admission
```

Fixture **chỉ tests**, bind127.0.0.1, bắt buộc opt-in. Native proof dùng product POST/CAS/auth/CSRF/
SQLite thật nhưng **admission/readiness/capabilities và completion được điều khiển synthetic**.
Public operational responses có header X-Controlled-Fixture; stats ghi controlled_admission=true,
controlled_completion=true, ocr_executed=false. Instance ensure_ready của service trong fixture là
callable controlled, queue bound riêng20 cho queued examples có sẵn; production default5 không đổi.
Không Tesseract/worker/OCR thực thi trong proof này, không suy readiness thật hoặc quality benchmark.

`/__reprocess/new` tạo clone riêng có confirmed revision3 để từng test đối chiếu trước/sau.
`cleanup` chỉ xóa rows của clones fixture đã tạo, giữ original11alpha/1beta của #182; assets nằm
trong disposable runtime ngoàiGit. Sau hai GET detail đã qua auth/owner check, fixture ghi kết
quả synthetic; GET tiếp theo thấy completion. New review1/draft/false-null và processed event này
là controlled data; reprocess_requested/CAS transaction là product API thật. Succeeded tạo+1run,
+1revision và+2events, document count không đổi. Old confirmed3 vẫn truy vấn được ở backend.

Controls ready/not-ready/succeeded/failed/unavailable, pause-completion/resume-completion,
truncate/hold/release chỉ cho tests. Truncate làm hỏng202 **sau** transaction để kiểm unknown ACK;
không là physical TCP-outage proof. Hold tối đa10s sau commit; stats posts đếm mọi POST attempt,
kể cả409/403, không đồng nghĩa mỗi attempt tạo run. Pending export native case dùng controlled
ReviewViewModel ticket, chưa là system SAF/export acceptance.

Cài hai debug APK lên emulator riêng rồi chạy:

```sh
adb -s '<task-emulator>' shell am instrument -w -r -e package vn.edu.docintel.android.reprocess vn.edu.docintel.android.test/vn.edu.docintel.android.acceptance.AcceptanceTestRunner
```

Default libraryProofBaseUrl=http://10.0.2.2:18182, có thể override instrumentation argument.
Proof phân biệt controlled Compose, Android TCP/CAS và actual-app UI. Bao gồm one-run/cancel-dialog,
new review, truncated ACK GET-only recovery, hai client409, owner/recreate/cancel, fresh readiness,
failed completion, dirty/export guards và new-run draft recreation. Raw logs/APK/AVD/DB ngoàiGit.
Chưa API24/real-device/TalkBack/native Tesseract/full upload-export hoặc OCR quality acceptance.
CI exact-head và Tuấn review độc lập vẫn cần trước tích hợp; không self-approve/merge/đóng issue.
