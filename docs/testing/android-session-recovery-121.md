# Android session/upload/recovery — #121

Owner **congtri2103**, reviewer **tuanqtb123-creator**; cha #100, UI packet riêng #122.
Kế hoạch, công cụ và native fault probes được giữ bên dưới. Đã có [execution trên main6f9ffb3](../reports/android-main-121-2026-12-12.md) ngày12/12/2026; independent evidence review của Tuấn và Leader acceptance còn PENDING.
`READY_TO_TEST` chỉ mở điều kiện chạy; không phải native PASS hoặc quyết định nghiệm thu.

## Source và ranh giới

Chạy trên checkout sạch của `main` sau khi source #106/#107/#110/#108 và probes #124 được tích hợp, giữ
correction R106-01, R107-01 và #112/#114. Snapshot approved heads trong
[plan](android-121-plan.json) là mốc kiểm ancestry, không là quyền merge hoặc bằng chứng
chúng đã vào main. Nếu owner thay head/cách tích hợp, reviewer phải đối chiếu lịch sử và
source trước khi cập nhật plan; không bỏ điều kiện để tạo kết quả xanh.

Coverage nền được đọc từ source #108 `8f3e7f9`; probes mới được đối chiếu tại `539a01c`
trên #124. Counts/PASS của hai nhánh không được chuyển thành kết quả main hiện hành.
Giữ backend/domain/API/schema/model/defaults và permission policy. Chỉ disposable
fixture, development `hoa_don_007` và synthetic identities, không gold/holdout/accuracy.

## Matrix và coverage cần kiểm

| ID | Đầu ra cần có | Coverage đang có ở source tham chiếu | Phần cần bổ sung bằng chứng trên main |
| --- | --- | --- | --- |
| B01 | Build debug/unsigned release, lint/JVM | Gradle tasks và portable core bridge | XML/logs đúng source; compile instrumented không là native execution |
| S01 | Session roundtrip, expired/revoked, owner | NativeSessionProofTest, NativeSessionUiTest | Native TCP/SQLite và fixture IDs, không dùng queued seed như OCR proof |
| S02 | CSRF/Origin/Requested-With, release network policy | NativeSessionProofTest và package policy | Negative status assertions + compiled APK/network policy |
| S03 | Logout local trước dispatch, late completion | NativeLogoutCancellationTest, SessionCoreTest | Tách JVM controls với native TCP; late actual204/injected401 ghi đúng loại |
| U01 | Encoded input/hash/admission/status/idempotency | NativeUploadProofTest, UploadInputTest | PNG/JPEG bytes thật, validation và backend count; known receipt retry khác lost ACK |
| U02 | Deadline/slots/cleanup/no late POST | NativeUploadDeadlineTest, UploadInputCancellationTest | Provider vẫn held khi timeout, count trước/sau release, slot retire/close evidence |
| U03 | Accepted202 ACK bị mất rồi explicit same-key retry | NativeLostAcknowledgementTest: drop delivery sau real202/commit, không đưa ID observer vào app | Chạy lại trên main; kiểm counters tại gateway boundary và backend counts, không gọi đây là packet capture |
| N01 | Offline trước POST và recovery GET-only | NativePreUploadOfflineTest + NativeKnownDocumentRecoveryTest: hai cửa sổ actual package network denial, restore trong finally | Chạy lại trên main, đối chiếu GET-only recovery/cùng document và restore rules; không suy rate/statistics từ một lượt |
| O01 | Late A ACK/401 không ảnh hưởng B | NativeLateOwnerAcknowledgementTest + NativeStaleUnauthorizedTest: real accepted response và actual revoked401 được giữ qua loginB | Chạy lại trên main; kiểm epoch/lease, owner denial và sessionB còn dùng được |
| P01 | Process death thật, empty RAM/no write replay | AcceptanceTestRunner + host verify_process_death | READY → host force-stop → new PID; fingerprint/counts unchanged, không suy server revoke |

Các class/method/path và loại evidence nằm trong plan. `inventory_coverage=existing` chỉ
nghĩa có source đã commit, không phải ca PASS hoặc source đã vào main. Gate giữ đủ các
dependency cũ và thêm commit539a01c/probe paths của124; không bỏ gate để mở nghiệm thu.
Bug mới phải có repro và dedupe trước khi mở issue. UI/null/CAS/chooser packet do
Tuấn phụ trách #122; #121 không chứng nhận thay packet đó hoặc chốt toàn bộ #100.

## Packet bàn giao

[Template](templates/android-121-evidence.json) cố ý để SHA/environment/artifact trống và
mọi ca `NOT_RUN`. Không chỉnh các giá trị này thành PASS nếu chưa có command và artifact
thực. Mỗi ca phải ghi loại evidence đúng: host compilation, native backend, scheduler/
provider/transport controls, network cut hoặc host process death. Không gọi mocks là native.

Packet cần source/dirty state, JDK/SDK/API/ABI, Tesseract/model hashes và fixture PNG hash.
JPEG derivative phải có actual encoded hash trong artifact của ca U01; hash PNG chỉ là
provenance nguồn, không thay hash upload JPEG. Lưu raw logs/XML/DB/APK ngoài Git; chỉ đưa
sanitized receipt/report phù hợp vào repository. Không lưu cookie/CSRF/password/response
payload hoặc nhận secure memory erasure khi platform có thể giữ String tạm.

Reviewer kiểm cả phép đo và nguồn artifact. Kiểm schema/consistency/hash chỉ bắt packet
sai hoặc trộn nguồn; không chứng minh test đã thực thi trung thực, OCR quality, server
revocation hoặc final approval. #100 tổng hợp hai packet sau review và đối chiếu SHA.

Camera/PDF picker/background upload, API24/real device/TalkBack conformance,
production HTTPS/signing/deployment và OCR quality thuộc scope khác.

## Quy trình chạy sau khi main đủ source

Các lệnh dưới đây là runbook cho lượt đo mới; kết quả lượt12/12/2026 được ghi riêng trong report ở trên. Dùng Python3.14 và dependencies
đã pin của backend. `prep` là checkout có công cụ này; `subject` là checkout sạch cần kiểm,
không lấy SHA của nhánh chuẩn bị làm SHA app. Điền đường dẫn mới của máy, không reuse runtime.

```sh
repo='<existing-repository>'
prep='<checkout-of-this-preparation-PR>'
subject='<new-detached-main-worktree>'
evidence='<new-private-artifact-directory>'
git -C "$repo" fetch origin main
git -C "$repo" worktree add --detach "$subject" refs/remotes/origin/main
mkdir -p "$evidence"
python "$prep/scripts/check_android_acceptance.py" --repository "$subject" \
  gate --output "$evidence/source-gate-before.json"
```

Exit0/`READY_TO_TEST` mở bước kiểm môi trường. Exit2/`BLOCKED` giữ các ca `NOT_RUN`; đọc
dependency/path trong receipt và chờ integration. Exit1 là lỗi input/tool/IO, không coi như
đã chạy ca hay đã có receipt. Công cụ **không fetch**: người chạy phải ghi thời điểm fetch,
remote và SHA vào packet; ref cũ hoặc ref dựng local không chứng minh trạng thái GitHub mới.
Sau squash/rebase/replacement head hợp lệ, ancestry có thể block dù source tương đương;
đối chiếu diff/correction với reviewer và cập nhật plan bằng PR, không tự xóa dependency.

1. Xác nhận subject SHA, Git sạch và source đã có đầy đủ correction. Giữ checkout ổn định
   suốt lượt đo; không fetch/switch/edit đồng thời. Nếu source đổi, tạo run mới.
2. Ghi `java -version`, Gradle wrapper version, SDK/build-tools, API36 và ABI của AVD riêng,
   phiên bản backend/schema và `tesseract --version`. Dùng JDK21/SDK36 theo Android README;
   reuse bộ công cụ đã kiểm, không suy có SDK là đã boot được emulator.
3. Đối chiếu hai model với `pipeline/src/document_pipeline/resources/tessdata-lock.json`
   và plan. Hash `data/product/images/hoa_don_007.png` và asset `synthetic-invoice.png`
   trong test APK; cả hai phải khớp fixture PNG của plan. U01 ghi riêng encoded JPEG/hash.
4. Chỉ dùng hai fixture loopback và runtime mới chưa tồn tại. Backend source/imports phải
   từ subject, không venv editable cũ. Từ subject root, chạy mỗi lệnh ở terminal riêng:

```sh
export PYTHONPATH="$subject/backend/src:$subject/pipeline/src"
cd "$subject"
uv run --project backend --locked python backend/tests/android_session_server.py \
  --runtime '<new-session-runtime>' --port 18096
```

```sh
export PYTHONPATH="$subject/backend/src:$subject/pipeline/src"
cd "$subject"
uv run --project backend --locked python backend/tests/android_session_server.py \
  --runtime '<new-native-runtime>' --port 18098 \
  --tesseract '<verified-executable>' --tessdata '<verified-pinned-model-directory>'
```

Port18096 là auth/queued-seed fixture, **không có OCR**; port18098 dùng worker/Tesseract thật.
Harness bind127.0.0.1, emulator gọi10.0.2.2. Các account/control endpoints chỉ là fixture.
Không dùng DB/tài khoản người dùng hoặc thay secure-cookie/HTTPS policy của release.
Nếu port bận hoặc runtime đã tồn tại, xử lý fixture của chính mình; không kill service khác.

5. Ghi serial/AVD/ADB server port. Dùng một AVD disposable API36, không dùng thiết bị có
   dữ liệu người dùng. Các ca đổi firewall phải có snapshot và restore kiểm được ở `finally`,
   kể cả khi assertion lỗi. Không chạy suite, network probes và process-death cùng lúc.
6. Từ subject `android/`, đặt `JAVA_HOME`, `ANDROID_HOME`, `ANDROID_SERIAL` đúng môi trường.
   Lưu stdout/stderr và exit code từng lệnh ngoài Git, giữ các failure trước đó:

```sh
./gradlew :app:clean :app:assembleDebug :app:assembleRelease \
  :app:lintDebug :app:lintRelease :app:testDebugUnitTest \
  :app:compileDebugAndroidTestKotlin
./gradlew :app:connectedDebugAndroidTest
```

Task compile instrumentation chỉ kiểm biên dịch. Full connected suite còn gồm UI của #122;
ghi nguồn/counts chung nhưng không chứng nhận packet UI thay Tuấn. Đọc testcase names,
fail/error/skip và XML, không chỉ dòng `BUILD SUCCESSFUL`. Suite xanh vẫn chưa tự đóng các
khoảng trống U03/N01/O01: cần các phép đo trong [fault probes](android-121-fault-probes.md).
Không tăng timeout/retry/suppress để làm mất failure. Phân loại và giữ artifact ca fail.

7. P01 dùng `android/tools/verify_process_death.py` từ subject sau khi cài debug app/test APK
   cùng source. Đọc help và runbook `android/docs/process-death-acceptance.md` **trên subject**.
   Driver phải thấy READY trước force-stop và PID mới; không gọi Activity.recreate là process
   death. Receipt VERIFIED/fingerprint là evidence riêng, không cộng vào JUnit counts.
8. Hash APK/XML/log/receipt và ghi packet dựa trên template. `command` là danh sách lệnh
   đã chạy, không phải lệnh dự định. Artifact dùng `{ "path": "relative/file", "sha256": "…" }`
   dưới một root riêng; không symlink/path traversal. Không commit raw payload/DB/APK hoặc secret.
   Ghi observations đúng kiểu bool/int theo plan, gồm cả các tuyên bố phải giữ `false`.
9. Gate lại subject sau lượt đo bằng output tên mới. Nếu bẩn/đổi SHA, packet chưa hợp lệ;
   kiểm delta và chạy lại phần bị ảnh hưởng trên source sạch, không sửa SHA trong receipt cũ.

```sh
python "$prep/scripts/check_android_acceptance.py" --repository "$subject" \
  gate --output "$evidence/source-gate-after.json"
python "$prep/scripts/check_android_acceptance.py" --repository "$subject" \
  validate "$evidence/android-121-packet.json" --artifact-root "$evidence" \
  --output "$evidence/packet-validation.json"
```

Validator exit0 là `EVIDENCE_COMPLETE_REVIEW_REQUIRED`, không phải approval. Exit2 là packet
chưa đủ hoặc source blocked; exit1 là packet/hash/IO không hợp lệ, không tạo receipt thành công.
Mỗi output phải mới, tool không ghi đè artifact trước. Packet chỉ được ghi completeness khi
mọi ca PASS có evidence; top-level `PASS` không được dùng làm quyết định nghiệm thu tự động.
Hai hash trong output là canonical JSON plan/packet; hash tool là bytes script thực thi.
Các hashes không xác thực người thực thi hoặc bảo đảm log phản ánh sự kiện thật.

## Review và nối packet

Trí ghi PR/source SHA, readiness trước/sau, counts và limitations trên #121. Tuấn tự review
phép đo, source và artifact bằng tài khoản `tuanqtb123-creator`; validator không kiểm/chứng nhận
reviewer. Kiểm riêng các ca gap/partial, late response controls, counts trước/sau và cleanup.
#121 giữ mở cho đến đủ acceptance sau integration và review. Không dùng `Closes #121` cho
PR chuẩn bị này. #100 nối packet #121/#122 sau khi đối chiếu cùng SHA hoặc reconcile delta.
