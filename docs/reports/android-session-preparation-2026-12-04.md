# Android session #96 — preparation 04/12/2026

congtri2103 với Codex hỗ trợ. **Chưa hoàn tất acceptance #96.** Chỉ tiếp tục issue
này; chưa triển khai #98/#100 hoặc làm thay bootstrap #95/picker #97/review UI #99.
[Contract và kế hoạch](../../android/docs/session-api.md),
[receipt kiểm tra](../evidence/android-session-preparation-2026-12-04.json).

## Source và phạm vi

Branch `feat/96-android-session-proof` từ exact main `da04ccf` sau PR #101.
CLI không truy cập được GitHub nên checkout riêng được nhập từ Git objects qua
connector chỉ đọc: SHA commit ký, toàn bộ 735 blobs/81 trees (gồm root) được kiểm hash,
commit/tree gốc giữ nguyên; không nhận nguồn của người khác là commits của Trí.
Checkout gốc và thay đổi AGENTS của người dùng được giữ nguyên. Không rewrite lịch sử.

Mã nằm trong cùng app source set, package `org.docintel.client`, không thêm app hay
Gradle module. Đây là core chuẩn bị để ghép Kotlin, chưa gắn UI/manifest/config.
`SessionCodec` hiện là **port**, chưa có JSON adapter Android thực. Test marker codec
là double, không trình bày thành JSON/backend/emulator integration. Cần chốt adapter
và lifecycle/background execution với Tuấn trước khi ghép.

Đã đọc metadata/build file của [PR #103](https://github.com/teamfuturetime/document-inteligence/pull/103)
head `51ddd988b2185dbf3e7bc249a538ddc99756d9da`: một module `app`, namespace
`vn.edu.docintel.android`, minSdk 24/JVM17. Source package riêng không trùng các paths
bootstrap. Đã bỏ `String.join` (API26) để không ép tăng minSdk24; host compilation
`--release 8` không thay cho Android lint/API compatibility hoặc Gradle build.

## Kết quả thực chạy

| Kiểm tra | Kết quả / giới hạn |
| --- | --- |
| Java core, source `2844ccf` sạch | 6 test classes PASS trên JDK/Javac21.0.1, bytecode target8; connection/codec doubles |
| Android session profile ASGI | 9 PASS: HTTP alias/Secure, debug Origin, X-Requested-With, CSRF, logout, expiry/revoke và account switch |
| Full backend/pipeline, source `443f5a7` | **540 passed, 9 failed, 0 skipped**. Cả 9 process cases fail tại socket bind loopback với `PermissionError [Errno 1]`, không phải Product checks đã xanh |
| Ruff check/format | PASS; format126files trên source Python không đổi sau full run |
| Generated contracts | 29 PASS; không đổi generated schema/types/examples |
| Data checks | 6 fixture samples, 150 synthetic parents PASS |
| Frozen evaluator replay | 30 historical recorded documents PASS, `new_inference=false`; không là OCR benchmark mới |
| Repository/diff checks | PASS trước handoff; chạy lại links/JSON/diff sau báo cáo |

Java tests kiểm URL release/debug và path escape; cookie theo host/path/Secure và
riêng client; request một lần, không follow redirect/retry write; response cap64KiB,
connect/read timeout và cancellation; late200/Set-Cookie/401 không thay state account
mới; logout mất ACK vẫn cleanup; 403 không tự coi là logout; discarded request không replay.
Caller chạy blocking transport ngoài UI thread; deadline kiểm giữa các lần đọc cùng
connect/read timeout, không tuyên bố có timer độc lập cho toàn bộ socket write.

ASGI tests gọi endpoints thật và SQLite tạm với provider `unconfigured`, không mock
auth/CSRF/origin hoặc đổi backend policy. URI `http://10.0.2.2:8000` chỉ được mô phỏng
ở TestClient, **không có socket/emulator**. Mặc định Secure cookie có thể login200
nhưng không được gửi lại qua HTTP; explicit debug profile dùng loopback login Origin
riêng, không thêm emulator alias vào insecure Origin allowlist. Health200 đi cùng
readiness503 và `ocr_ready=false` được giữ trung thực. Ownership matrix tài liệu của
suite hiện có dùng inference doubles; không nhận nó là native OCR proof.

Sau source full run443f5a7 chỉ Java cookie-header compatibility đổi tại2844ccf;
Python/backend code và tests không đổi. Sáu Java groups được chạy lại trên source mới.
Không skip/đổi expected assertions hoặc xóa failures để báo xanh.

## Tái lập

Từ repo root, dùng Python/dependencies đã setup theo README. Các output paths phải mới:

```sh
python scripts/check_android_core.py --output runtime/verification/android-core-new.json
uv run --project backend --locked pytest backend/tests/test_android_session_profile.py -q
uv run --project backend --locked pytest backend/tests pipeline/tests -q
uv run --project backend --locked ruff check backend scripts pipeline
uv run --project backend --locked ruff format --check backend scripts pipeline
uv run --project backend --locked python scripts/generate_contracts.py --check
uv run --project backend --locked python scripts/check_repository.py
uv run --project backend --locked python scripts/check_data.py
uv run --project backend --locked python scripts/check_evaluation_regression.py
```

Lượt local dùng venv locked hiện có từ checkout gốc với `PYTHONPATH=backend/src:pipeline/src`
trỏ **checkout issue96**; không install/đổi global tools. Full runtime XML/JSON ở ignored
`runtime/verification`, hashes trong receipt; không commit tokens/passwords/DB/uploads.

## Handoff và phần còn thiếu

1. Discussion #102 chưa đọc/đăng được: connector từ chối Discussions URL, CLI bị chặn mạng;
   browser runtime không có trong phiên. Draft gửi Tuấn được chuẩn bị ngoài Git, chưa
   có comment URL hoặc đồng thuận interface. Không dùng issue comment thay Discussion.
2. Tuấn review/integrate #95; thống nhất package/interface và JSON adapter thật. Không
   sửa Gradle/namespace/CI của #103 trong nhánh #96 khi chưa ghép source đã nghiệm thu.
3. Thêm Android binding/config/debug network exception và INTERNET permission trong
   scope #96 sau bootstrap; release HTTPS và TLS trust mặc định giữ nguyên. Hiện PR #103
   cố ý chưa có INTERNET, nên core này chưa có đường gọi backend từ app đã build.
4. Chạy Gradle build/lint/JVM/instrumented và emulator thật qua10.0.2.2 với backend thật:
   health/readiness, login/logout/expired/revoked, cookie/CSRF/Origin và hai owner. Cần
   Android SDK/emulator và quyền bind loopback, hiện chưa có. Native OCR/whole-flow quality
   vẫn tách khỏi session proof.
5. Push branch, mở Draft PR Refs #96, Tuấn review và CI đúng pushed head trước nghiệm thu.
   Hiện chưa push/PR/CI cho nhánh này; #96 giữ mở. Không chuyển sang #98 trước gate đó.

Nguồn API nền: [backend auth](../../backend/src/docintel/api/auth.py),
[identity/CSRF](../../backend/src/docintel/api/identity.py),
[settings/profile](../../backend/src/docintel/config.py),
[Android String.join/API26](https://developer.android.com/reference/java/lang/String#join(java.lang.CharSequence,%20java.lang.Iterable)).
