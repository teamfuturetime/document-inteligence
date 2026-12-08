# Android session/upload/recovery — chuẩn bị #121

Owner **congtri2103**, reviewer **tuanqtb123-creator**; cha #100, UI packet riêng #122.
Đây là kế hoạch và công cụ chuẩn bị. **Chưa có kết quả nghiệm thu sau tích hợp.**
`READY_TO_TEST` chỉ mở điều kiện chạy; không phải native PASS hoặc quyết định nghiệm thu.

## Source và ranh giới

Chạy trên checkout sạch của `main` sau khi #106/#107/#110/#108 được tích hợp, giữ
correction R106-01, R107-01 và #112/#114. Snapshot approved heads trong
[plan](android-121-plan.json) là mốc kiểm ancestry, không là quyền merge hoặc bằng chứng
chúng đã vào main. Nếu owner thay head/cách tích hợp, reviewer phải đối chiếu lịch sử và
source trước khi cập nhật plan; không bỏ điều kiện để tạo kết quả xanh.

Coverage dưới đây được đọc từ source #108 `8f3e7f9`; đó là inventory lịch sử, không phải
lần chạy mới. Không copy counts/PASS của source đó thành kết quả của main hiện hành.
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
| U03 | Accepted202 ACK bị mất rồi explicit same-key retry | Chưa có committed method tái hiện mất202ACK trong inventory này | Cần native/backend + transport fault probe; không thay bằng healthy retry hoặc old reviewer report |
| N01 | Offline trước POST và recovery GET-only | NativeOfflineRecoveryTest chỉ kiểm session refresh/identity/count | Cần pre-upload cut và known-document polling recovery; ghi restore firewall nguyên trạng |
| O01 | Late A ACK/401 không ảnh hưởng B | NativeSessionProofTest, SessionCoreTest, owner-change upload test | Cần giữ/deliver ACK sau owner switch; healthy owner rejection không thay late-response probe |
| P01 | Process death thật, empty RAM/no write replay | AcceptanceTestRunner + host verify_process_death | READY → host force-stop → new PID; fingerprint/counts unchanged, không suy server revoke |

Các class/method/path và loại evidence dự kiến nằm trong plan. `gap`/`partial` không được
đổi thành PASS chỉ vì full suite chạy xanh. Có thể bổ sung probe sau khi source main sẵn
sàng; bug mới phải có repro và dedupe trước khi mở issue. UI/null/CAS/chooser packet do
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
