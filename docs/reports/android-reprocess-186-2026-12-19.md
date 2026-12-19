# Android reprocess with latest-run CAS — 18–19/12/2026

Issue [#186](https://github.com/teamfuturetime/document-inteligence/issues/186),
PR [#206](https://github.com/teamfuturetime/document-inteligence/pull/206).
Trí/congtri2103 với Codex hỗ trợ; reviewer độc lập Tuấn/tuanqtb123-creator chưa review.
Stacked base `302f1db413482daf765a8f29f16147d3f2e1479f` của #182/PR194; không cộng commits cha.
Code/test tree kiểm cuối `3d7291bb383538f77aabb4731c48d0b797711487`; handoff sau đó chỉ docs.
Chưa approve/merge hoặc đóng issue.

## Kết quả

[Flow, budgets, lifecycle và controlled runbook](../../android/docs/document-reprocess.md).
Từ library: fresh readiness/capability/schema + latest GET → explicit confirmation → one JSON CAS
POST202 → bounded GET poll.409 đọc latest và chờ adopt; unknown ACK/cancel/timeout chỉ GET để đối
chiếu. Không upload lại bytes hoặc dùng upload idempotency key. Provider/readiness failure không
bị báo thành succeeded. Old review/export không mang sang new target; completed new-run draft giữ
identity qua recreation. Navigation/review reads bị khóa khi request chưa rõ, không tạo comparison
của old run cản recovery. Owner/backend/source gates và no-replay giữ qua STOP/recreation.

BackendStatus giữ supported_schemas/features trước đây đã parse nhưng bỏ qua. ReviewHttp có
expectedStatus mặc định200,202 chỉ cho POST; ReviewWorkspace có readsEnabled mặc địnhtrue cho
consumer cũ. Backend production/domain/OpenAPI/toolchain/permissions không thay đổi. Fixture/test
controls riêng trong backend/tests, không route hoặc provider fallback sản phẩm.

## Validation

- macOS13.5ARM64, Oracle JDK21.0.1, Gradle8.13/AGP8.13.2, SDK36/BuildTools35.0.0,
  AOSP API36arm64/emulator36.1.9, AVD riêng của lượt làm việc. Backend Python3.14.5 environment
  có sẵn/PYTHONPATH checkout; local không phải fresh locked install.
- Debug/instrumented APK, lintDebug, **130JVM PASS** (30reprocess),0fail/error/skip. Có prepare/
  admission/CAS/header/identity/byte wipe, bounded poll,409/unknown recovery, pause/owner/context,
  export guard và regressions GET failure sau202 so với POST503 trong chu kỳ mới.
- Fresh native tổng hợp **33PASS**,68.342s:16reprocess,3BackendProbe,10library,4shell.16reprocess
  gồm3controlled Compose,2Android TCP và11actual-app UI; pending export window là controlled
  ReviewViewModel ticket, không gọi đó là system SAF/export proof. Không cộng subset runs vào total.
- Native real product POST/auth/CSRF/CAS/SQLite: một request hợp lệ tạo+1run trên cùng document,
  old confirmed revision3 giữ nguyên; new completion có draft1/false-null, không quyền export cũ.
  Cancel dialog không POST. Hai client độc lập tạo202/409, chỉ+1run; app GET/adopt không submit lại.
- Truncated202 sau persistence: không auto GET/POST khi ACK không rõ; user GET→comparison→adopt→
  GET completion, vẫn một POST/run. Held ACK/recreate/owner switch, cancel polling không POST thêm.
  Fresh admission đổi sau UI snapshot chặn POST; not-ready UI disable; failed completion không form/
  export. Dirty/export ticket chặn prepare. New-run amount25 draft qua recreation giữ run/revision1,
  không save/event/POST bổ sung. Library/shell regression giữ original dataset như trước.
- Backend/pipeline **736PASS**,87.79s ngoài sandbox;6fixture tests PASS. Ruff check/format144files,
  contracts29, repository check, manifest6/product150samples/evaluator6contract fixtures và whitespace
  PASS. Evaluator contract không là quality benchmark. CI exact final head chờ lúc commit report;
  run URLs/live review status cập nhật tại PR206.

## Controlled proof và phần chưa nghiệm thu

Không có Tesseract executable trong PATH cho lượt này. Fixture bắt buộc --controlled-admission,
header X-Controlled-Fixture và stats controlled_admission/completion=true, ocr_executed=false.
Readiness/capabilities/service admission là controlled test seam; completion/review1/processed event
được ghi synthetic sau các GET đã qua owner/auth check, **không chạy worker/OCR thực**. Chỉ product
reprocess_requested/CAS/auth transaction là thật. Confidence unknown. Không suy native Tesseract,
production provider readiness, physical TCP outage, OCR quality hoặc write/export workflow từ đó.

Queue bound fixture20 dành chỗ cho pending examples sẵn có; production default5 giữ nguyên.
Mỗi test tạo clone riêng, cleanup chỉ rows của clones đã tạo, giữ original11alpha/1beta. Stats posts
đếm attempts (kể cả409/403); run/event/revision deltas đo persistence riêng. Hold10s và truncated ACK
được khai báo controlled. Chưa API24/real-device/TalkBack/full upload-export/native OCR acceptance.
CI pass không thay independent review hoặc quyền merge; parent194 vẫn cần trước tích hợp main.

## Failed attempts và correction

Fixture đầu gặp429 ở5tests vì library seed đã vượt default5pending slots; chưa commit fixture lúc
đó. Sửa instance-only fixture settings sang valid bound20; giữ asserts CAS/auth/delta,6/6 rồi full736
PASS. Không nới production queue hoặc bỏ check_capacity. Sau ngắt lượt, ADB daemon không còn chạy,
sandbox chặn socket5037; khởi động lại bằng quyền thực thi phù hợp, dùng lại đúng AVD của task.

Rà soát cuối phát hiện HTTP503 từ GET poll sau ACK bị phân loại như rejected POST, làm mất recovery
UI. Commit19 theo dõi ACK riêng, giữ known run trong GET-only recovery cho503/IOException; regression
cũng giữ POST503 trong chu kỳ mới là rejected dù còn result cũ. Full130JVM/lint và fresh33native xanh
sau correction, không rewrite history hoặc dùng failed attempt làm PASS.

Raw logs/APK/AVD/runtime ngoàiGit. #183/#184 là sibling PRs từ #182; Tuấn giữ UI #187–#191.

## Đồng bộ dependency sau review R194-01 — 19/12/2026

Nhận parent0a4170e bằng merge giữ20feature commits; giữ cả runbook link reprocess và correction
note library khi resolve doc EOF. Reprocess bind/visibility/retained-result/context-lock/lifecycle
đều từ chối LibraryOwner chưa cấu hình. Regression giữ known result rồi đổi backend rỗng phải
clear, không prepare/POST/GET hoặc retain dữ liệu. Fresh debug/instrumented build, lint và133JVM
PASS (31reprocess);36native PASS (16reprocess/3probe/13library/4shell), gồm3empty-backend/
release-default regressions mới. Release defaults chỉ debug host, chưa release APK. Backend736
ở trên là lượt trước; Kotlin/docs integration không thay backend, fixture controlled/noOCR giữ
nguyên. CI integration head mới cập nhật ở PR206, parent194 cần review lại trước tích hợp main.

## Đồng bộ main và đổi base PR206 — 19/12/2026

Merge main70a89b2e4fab77126a3ec36c5e28dcccb1b344bf từ b30e5d0 và chuyển PR206 về main sau library194/source192. Không conflict; giữ theme/source/library cùng reprocess gates. Production reprocess logic không đổi. Giữ20feature commits và các integration merges, không rewrite/squash.

Fresh debug/instrumented build/lint PASS;183/183JVM,48/48nativeAPI36arm64 (16reprocess/3probe/13library/9source/4shell/3theme-control),10/10focused backend reprocess/library/source PASS. Contracts29/repository188Markdown/Ruff check/format148files và diff PASS. Full736backend lịch sử không phải fresh local full-suite này.

Lượt build đầu JVM/Gradle daemon crash tại C1 CompilerThread0; giữ hs_err/log ngoàiGit, chạy lại --no-daemon cùng JDK/pins/code đạt. Lượt native đầu47/48: pending-export case kiểm nút trước khi session refresh sau cancel hoàn tất. Privacy gate ẩn panel khi chưa verified là hành vi hiện có; harness chỉ đợi hết export ticket nên assertion có race. Sửa chờ session verified/not-busy và đúng một nút chuẩn bị xuất hiện, giữ assertion nút enabled và thêm kiểm không POST sau cancel. Giữ timeout5s, không sleep/retry hoặc nới assertions. Targeted guards2/2 rồi full48/48 đạt; không cộng subset vào48. Full build/lint/JVM chạy lại sau sửa test đạt.

Product POST/CAS/auth/CSRF/SQLite là thật nhưng admission/readiness/capabilities/completion là controlled synthetic, ocr_executed=false; không Tesseract/OCR worker. Truncated ACK không physical outage, export ticket không systemSAF, release-default composition chỉ debughost. Không claim release/API24/real-device/TalkBack/fullviewer/nativeOCR/quality. CI exact-head và review độc lập Tuấn cập nhật trên PR206; issue186 còn mở.
