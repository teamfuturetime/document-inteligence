# Fault probes và phương pháp đo — #121

Đây là thiết kế phép đo cho U03/N01/O01/S03. Đã có [main6f9ffb3 execution](../reports/android-main-121-2026-12-12.md), assertion-backed observations và raw packet; independent review còn PENDING, không tự coi trace granularity đã được reviewer chấp nhận.
Probes U03/N01/O01 đã có tại #124/source539a01c và được chạy preflight trên nhánh.
Nghiệm thu main vẫn cần [source gate](android-session-recovery-121.md) và review nguồn/phép đo.
Inventory hoặc branch PASS không tự điền PASS vào template main.

## Probes đã commit và giới hạn

`NativeLostAcknowledgementTest` gọi AndroidUploadGateway thật tới real202/SQLite commit,
rồi cố ý bỏ delivery trước ViewModel; retry dùng cùng object operation/key/lease/input.
Counters là accepted calls tại gateway boundary, được đối chiếu document/run và backend counts;
không phải TCP packet capture hoặc fault tự xảy ra trên mạng thực tế.

`NativePreUploadOfflineTest` cắt mạng package trước admission. `NativeKnownDocumentRecoveryTest`
giữ first poll sau khi app có accepted ID, cắt mạng thật rồi cho status GET chạy; lỗi TCP giữ
known document và explicit retry chỉ poll. Cả hai snapshot/restore firewall trong finally,
kiểm rules cuối và backend counts. Lượt full90 trước commit539a01c dùng poll exception có kiểm
soát; hai network cases chạy sau đó dùng actual network denial. Không trộn hai loại evidence.

`NativeLateOwnerAcknowledgementTest` giữ accepted response A thật qua cancellation/loginB;
`NativeStaleUnauthorizedTest` giữ status401 thật của revoked A tại HttpURLConnection trước
ProductHttp lease check. SessionB còn dùng được qua GET; backend foreign document trả404.
Không tự sinh401 hoặc sửa backend/auth. Test-only controls không được đóng gói vào app release.

[Báo cáo branch preflight và hashes](../reports/android-recovery-probes-2026-12-10.md) ghi
source/counts/giới hạn; reviewer còn phải đọc raw artifacts. Các yêu cầu trace/packet dưới
đây vẫn áp dụng cho lần chạy main, không được rút gọn thành counters hoặc một bool PASS.

## Phân biệt native với controls

Giữ Android ContentResolver/client/ViewModel, TCP, session fixture và SQLite thật cho đường
cần đo. Điểm giữ/drop/deliver chỉ nằm trong test-only transport/proxy hoặc scheduler wrapper,
ghi rõ vị trí và sự kiện được điều khiển. Wrapper gọi fake gateway hoàn toàn chỉ là state test,
không thay cho native/backend. Không sửa production auth/routes/timeouts hoặc tự bật fault trên
backend người dùng. Không ghi token/cookie/key thô vào trace; dùng opaque labels và hashes.

Các source tham chiếu có `UploadViewModel`, `UploadOperation`, `AndroidUploadGateway`,
`ProductHttp`, `SessionClient` và `ApiTransport`. Khi viết probe, đối chiếu API từ main thực;
không giả định tất cả lớp có seam inject transport và không thay test-only seam thành app feature.
Giữ raw receipt gốc; nếu redaction làm đổi bytes, hash bản sanitized riêng và ghi derivation.

Trace cần run ID, subject SHA, monotonic event order, fixture instance, owner/lease labels,
operation/input fingerprints, method/path class, backend document ID/count và fault category.
Thời điểm wall-clock giữa host/emulator không tự chứng minh thứ tự; dùng latch/handshake có
acknowledgement. Ghi assertion trước khi nhả gate và cleanup cuối, không chỉ kiểm sau khi kết thúc.

## U03 — accepted202 ACK không tới caller

1. Fixture native rỗng, A đăng nhập và input đã được validate. Ghi counts ban đầu. Tạo một
   operation với key/lease/input cố định, không tạo operation mới khi retry.
2. Lần POST đầu phải tới backend thật. Chỉ drop response **sau** khi backend đã commit một
   document và trả accepted202; ghi document ID từ bên quan sát, không đưa ID đó ngược vào
   ViewModel. Drop trước dispatch hoặc ném exception không gửi POST không phải lost accepted ACK.
3. Caller thấy unknown connection và có thể retry. Chờ qua reconnect/resume/recomposition
   có kiểm soát; chứng minh POST vẫn là1 trước thao tác explicit. Không dùng sleep cố định như
   bằng chứng duy nhất rằng không replay; observer phải bao trùm cửa sổ hành động đã ghi.
4. Người chạy/test gọi explicit retry một lần, cùng operation/key/lease/input. POST count thành2,
   backend document delta vẫn1 và receipt hồi phục đúng document. GET/poll đọc trạng thái thật.
   Ghi `automatic_replays=0`. Không gọi healthy repeat sau ACK đã biết là mất ACK.
5. Đối chiếu method/count trace với snapshot read-only backend, không chỉ list hiển thị UI.
   Nếu owner/input thay trong thời gian chờ, operation cũ phải bị loại; không dùng key cũ cho B.

PASS evidence dự kiến: native/backend logs đã sanitize, event trace tại điểm drop, hashes input,
hai POST fingerprints, before/after counts và cùng document ID. Counter bool không thay integer.

## N01 — offline trước POST và known-document recovery

Đây là hai cửa sổ riêng, không suy từ một test offline session refresh.

**Trước POST:** snapshot rules/network của AVD riêng; tắt đường mạng của package bằng cơ chế
đã kiểm và thực hiện upload. Backend count delta0 và request observer không nhận POST.
Khôi phục network, trigger reconnect/lifecycle; trước thao tác explicit tiếp theo không có POST.
Nếu bấm retry, ghi đó là hành động mới, không đổi tên automatic replay thành explicit.

**Đã có document ID:** cho POST thật trả receipt, giữ result trong ViewModel; ngắt mạng khi
poll, ghi ERROR/paused result còn document ID. Sau restore, explicit recovery phải dùng GET
cho chính document đó, không gọi upload lại. Trước/sau recovery POST count không tăng và
document delta không đổi. Không truyền ID qua test để che việc app đã làm mất known result.

Chạy tuần tự; lưu original rules và restore trong `finally` kể cả timeout/assertion fail. So sánh
rules cuối với snapshot, xác minh network hồi phục. `network_settings_restored=true` cần artifact,
không điền mặc định. Root/capability không đủ thì ghi Blocked cho probe, không nới production.

## O01 — phản hồi A muộn sau khi B đã xác thực

1. A đăng nhập; giữ một response thật sau backend xử lý nhưng trước caller apply state.
   Ghi expected owner/lease/generation và document. Với ACK, giữ actual response. Với401,
   phân biệt revoked/expired backend response thật và injected status; báo riêng từng loại.
2. Đổi session sang B và chờ B được xác thực thật. Ghi epoch/owner/current identity tại điểm
   này. Giữ old callback sống có kiểm soát ngay cả nếu request đã cancel; chỉ test successful
   cancellation không chứng minh late callback bị chặn.
3. Nhả phản hồi A. Assert result A không xuất hiện, B vẫn là owner hiện hành và cookie/lease B
   còn dùng được qua GET thật. Stale401 của A không được logout B hoặc clear state mới.
4. B đọc/ghi document A bị từ chối theo contract (404 owner isolation); kiểm count không có
   write replay. Backend denial và UI stale-result guard là hai assertions khác nhau.
5. Cleanup nhả latch/đóng stream/worker ngay cả khi failure; ghi tiến trình mới không bị treo
   do slot còn giữ. Controlled delayed delivery không được mô tả như lỗi mạng ngoài đời đã quan sát.

## S03 — logout bị hủy trước IO

Giữ dispatcher trước khi logout request có thể gửi; gọi logout rồi chuyển background/cancel.
Identity/cookie/lease local phải bị dọn trước khi IO dispatch. Nếu POST logout chưa gửi, ghi
`unsent_logout_revocation_claim=false`: session phía server có thể vẫn sống tới TTL/revoke riêng.
Tiếp tục login B và nhả completion/cleanup A; B phải còn hợp lệ. Ghi actual204 và injected401
riêng, không dùng một mocked response để khẳng định server A đã revoke.

## Đưa vào packet

Mỗi probe thêm implementation/test có thể review, lệnh, điều kiện fault, fixture và artifact hash.
Tách assertion/cleanup failures; giữ cả failure đầu và lượt sửa đã chạy, không cộng nhiều lần chạy
thành số testcase độc lập. Ca không có artifact vẫn NOT_RUN/PENDING/FAIL theo trạng thái thật.
Validator chỉ kiểm các observations khai báo; Tuấn phải kiểm observer/fault seam và raw evidence.
Nếu probe phát hiện bug, dedupe với #111 và issue/PR đang mở, ghi repro đúng source trước sửa.
