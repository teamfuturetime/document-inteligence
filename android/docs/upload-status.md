# Upload/status #98 — integration contract

Owner congtri2103, Codex hỗ trợ; reviewer **Tuấn — tuanqtb123-creator**.

Correction R107-01: deadline/cancel của upload nay bao cả provider acquisition/MIME/query/open/read,
với process-wide bounded ownership và cleanup ngoài main. [Report mới](../../docs/reports/android-uri-deadline-2026-12-05.md)
và [receipt43JVM/71native](../../docs/evidence/android-uri-deadline-2026-12-05.json).
Provider không hợp tác vẫn chiếm slot đến khi trả về; reader mới fail an toàn khi hết hai slot,
không xếp thêm công việc hoặc tự POST sau timeout. Số43/62 bên dưới là evidence trước correction.
Nhánh `feat/98-android-upload-status` kế thừa #96/PR#106 và #97/PR#105.
Hai dependency chưa merge main phải được ghi rõ trên PR; source/authorship của Tuấn giữ nguyên.
Backend domain/OpenAPI là nguồn chuẩn; không đổi schema/auth/provider/defaults.

## Các mốc triển khai và kiểm chứng

1. Tích hợp session/picker → merge dependency, build/lint/JVM/instrumented compilation.
2. Session lease chứa owner/generation → host/native tests chống stale401/đổi account.
3. URI snapshot revalidation → content/MIME/actual cap/digest/permission tests.
4. Product JSON mapping → contract tests cho document/run/result/error, giữ prediction/review riêng.
5. Raw upload transport → fixed length, query encoding, cap, cancel/no redirect/no auto retry.
6. Readiness/capability gates và idempotency operation → key ổn định khi manual retry cùng owner/input.
7. Bounded poll/ViewModel → queued/running/terminal, timeout/cancel/rotation/late results.
8. UI picker→upload/status → owner change clears input/result; không tự replay login/upload.
9. Native Tesseract integration → synthetic content URI→raw202→poll→model result; provider thật.
10. Evidence/runbook/PR → đúng source SHA, checks thật và reviewer; #100 nghiệm thu riêng.

## Input và ownership

#98 dùng `SelectedImage(uri,mimeType,displayName?,sizeBytes,sha256)` của #97.
Mỗi upload/manual retry tự reopen/close ContentResolver stream, kiểm permission/MIME/signature,
actual5MiB và digest của snapshot; nội dung đổi yêu cầu chọn lại. Không upload bitmap preview,
chuyển URI thành filesystem path hoặc persist grants/encoded bytes để background upload.

Một operation gắn owner + session generation + input digest + document_type/data_origin + UUID key.
Chỉ retry tường minh cùng operation trong cùng session; khác owner/input/config không tái sử dụng.
Trước gửi và sau nhận phải kiểm lease. Nếu kết quả write chưa rõ, giữ key cho retry cùng operation;
không tự retry POST hoặc suy accepted202 là OCR thành công.

Readiness/capabilities được đọc trước upload; backend admission vẫn có thẩm quyền. Poll chỉ GET,
bounded/deadline/cancel, verify document/run/hash/type/origin trước publish. Session đổi/xóa input
vô hiệu state/result cũ. Config recreation giữ ViewModel; process restart bắt đầu trống.

## Phạm vi

Raw PNG/JPEG theo OpenAPI với `document_type`, `data_origin`, optional filename và Idempotency-Key.
UI chọn synthetic/sample tường minh, trạng thái và kết quả máy; review/null/CAS/export UI thuộc #99.
Native #100 sau các lát cắt tích hợp; không camera/PDF/background upload/public deployment.
Không nhận controlled-provider/mock kết quả là native OCR evidence.

## Chạy và nghiệm thu

Trong app: cấu hình/session login → chọn PNG/JPEG → chọn loại tài liệu và nguồn synthetic/sample
→ **Gửi ảnh để xử lý** → accepted/polling → **Kết quả máy**. Kết quả máy chưa phải bản review.
Sau ACK chưa rõ, chỉ **Thử lại cùng thao tác** giữ key; nếu đã biết document thì retry chỉ GET poll.
Không có POST retry tự động. Đổi account/input/config xóa operation cũ; config recreation giữ key,
document/run và các lựa chọn loại/nguồn. Background hủy theo dõi, không hứa dừng worker server.
Process restart không khôi phục input/key và không tự gửi lại. Nút gửi mới khóa khi đang giữ
operation chưa rõ kết quả; chọn input/loại/nguồn khác là một hành động mới tường minh.

Fixture session và native Tesseract phải dùng runtime mới, cùng helper của #96:

```sh
uv run --project backend --locked python backend/tests/android_session_server.py \
  --runtime runtime/android-session-new --port 18096
uv run --project backend --locked python backend/tests/android_session_server.py \
  --runtime runtime/android-upload-new --port 18098 \
  --tesseract '<verified-tesseract-executable>' --tessdata '<verified-tessdata-directory>'
```

Native profile bắt đầu không document; ảnh phải qua raw upload thật. Không monkeypatch OCR,
không fixture fallback; model/config verification của backend giữ nguyên. `synthetic-invoice.png`
trong test APK là bản không đổi của development `hoa_don_007`; manifest/hash guard nằm trong
`backend/tests/test_android_upload_asset.py`. Xem asset README cho correction history lượt đầu.

```sh
cd android
./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
ANDROID_SERIAL='<task-emulator>' ./gradlew :app:connectedDebugAndroidTest
./gradlew :app:assembleRelease :app:lintRelease
```

Full suite cần cả hai fixture đang chạy. Core/session tests, controlled provider/ports,
native TCP/Tesseract và native UI chain được ghi riêng trong report. CI compile instrumented
tests, không chạy emulator/OCR trên Android. Không nhận kết quả workflow là accuracy benchmark.

## Handoff #99/#100

`ProductDocument` giữ document/run/type/origin/hash/status, machineFields và persisted review/payload
riêng; `DocumentValue.Missing`, Text và Integer giữ null/0 khác nhau. `SessionClient.Lease` gắn
issuer client + backend + owner + generation; #99 phải verify trước/sau mọi request, không tự replay
review/confirm khi mất ACK hoặc đổi owner. Review explicit-null/CAS/export UI do Tuấn tiếp tục.
Reviewer PR #98: **tuanqtb123-creator**. Independent review/Leader integration còn pending.

## Correction R106-01

PR106 logout correction đã được merge vào nhánh98; prepareLogout xóa session/generation
ngay khi nhận intent. Lease đã cấp cũng stale trước IO; không cấp lease mới khi anonymous.
Regression riêng kiểm old lease/old401 không ảnh hưởng beta login sau đó.
Clean build/lint debug-release,43JVM/62native PASS; [receipt](../../docs/evidence/android-upload-logout-correction-2026-12-05.json)
ghi hashes/nguồn và phân biệt worktree lúc chạy với commit sau đó.
[Report correction](../../docs/reports/android-logout-cancellation-2026-12-05.md) của96 giữ evidence riêng.
Independent review của Tuấn và CI actual head vẫn theo PR107; không tự merge hoặc đóng98.
