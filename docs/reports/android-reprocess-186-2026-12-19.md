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

## Xử lý conflict với main sau PR199 — 19/12/2026

PR206 tại `aa3fdfd2b20ee30417340834844daae008612c1a` bị CONFLICTING/DIRTY, chưa có
official review hoặc inline finding. Ghép main `e7d5e5a4ca4b22d2106fdb6cc9979d659b17d997`
đã chứa History199, Filters197 và Review progress203. Resolve bốn file AppShell,
ReviewWorkspace, Android README và document-library; giữ lịch sử, không rewrite/squash.

AppShell giữ filter callback, HistoryPanel và toàn bộ Reprocess/context/privacy gates.
History và Review cùng nhận effective target, bao gồm result của run mới; retained identity
không được render khi session/lifecycle không hợp lệ. ReviewWorkspace giữ cả readsEnabled
trong lúc reprocess khóa context và `key` theo owner/document/run/input của main để reset
focus/navigation khi đổi target. Không đổi backend production/schema/toolchain/permissions.

Thêm native regression chọn filter hóa đơn, mở History, chạy lại đúng một POST/run, đối chiếu
latest History và Review sang run mới, progress0/N và giữ filter. Refresh History đọc event
processed với nhãn tiếng Việt, không tăng posts/runs/revisions/events/document_writes.
BackendProbe test giữ schemas/features admission khi nhận optional Gemini metadata, thay vì
kỳ vọng rỗng của test main trước khi Reprocess lưu metadata này. Không nới parser/admission.

Validation trên macOS13.5arm64/JDK21.0.1/Gradle8.13/AGP8.13.2/SDK36/BuildTools35, AVD API36
riêng/emulator36.1.9. Debug APK, instrumentation APK, lintDebug và **232/232 JVM** đạt,
0fail/error/skip. Chạy từ root với JDK/SDK/cache task theo Android README:

```sh
android/gradlew -p android --offline --no-daemon :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug --console=plain
```

**76/76 native unique tests** trên APK cuối, hai lượt không trùng:

- **22/22**,60.924s:17Reprocess và5BackendProbe; libraryProofBaseUrl trỏ fixture reprocess
  loopback18186 với --controlled-admission. Bao gồm regression ghép mới, CAS/auth/CSRF,
  unknown ACK/409 GET-only recovery, owner/pause/recreation, draft và pending export guards.
- **54/54**,108.325s:12History,13Library,9Source,4Shell,3ThemeControl và13ReviewProgressNavigation.
  Dùng history fault fixture riêng loopback18184 và source fixture riêng18185. Không cộng
  các lượt lỗi trước vào76 hoặc gọi đây là full native toàn app/Filters suite.

Môi trường Python3.14.5 riêng tạo bằng `UV_PROJECT_ENVIRONMENT=<task-venv> uv sync --project
backend --locked`. **17/17 focused backend tests**,9.21s: reprocess/history/history_fault/filter/
library/source fixtures. Contracts29, repository200Markdown, Ruff check/format171files và diff
check đạt. Full736backend ở trên là lịch sử; không rerun full backend/pipeline local lượt này.

Giữ log ngoài Git: lượt native Reprocess đầu **16/17**, ca mới mong processed event trước manual
refresh dù snapshot được lấy khi run còn pending; sửa test theo snapshot/manual refresh đã đặc tả,
giữ assertion processed sau refresh. Lượt Probe đầu **4/5**, test optional cloud keys vẫn kỳ vọng
schemas/features rỗng; sửa expected giữ nguyên metadata admission của payload. Chạy lại trên
APK test cuối đạt22/22 và54/54, không sleep, tăng timeout hoặc bỏ assertion để che lỗi.

Native dùng synthetic seeded data, admission/completion/faults controlled, ocr_executed=false.
Không worker/Tesseract/OCR thật, release APK/API24/real-device/TalkBack/fullviewer/SAF acceptance.
CI đúng head mới và yêu cầu Tuấn review cập nhật trên PR206; không tự approve/merge/đóng186.

## Correction R206-01 — callback 409 đã vào hàng đợi

Sửa trên reviewed head `ec75fcddd9aa48f6646e49be75e74f95ca849ebd`. Nhánh confirm trước
đây nhận HTTP409 rồi ghi PREPARING/CONFLICT trước khi readComparison kiểm tra binding/epoch.
Nếu Main callback đã xếp hàng trước cancel/pause/đổi context, coroutine vẫn có thể nhận lỗi
đó sau khi bị hủy, ghi đè RECOVERY_REQUIRED hoặc IDLE rồi không còn công việc hoàn tất nó.

Thêm guard `binding !== capture || epoch != generation` ngay đầu catch Exception của confirm,
trước phân loại lỗi, cập nhật state hoặc gọi readComparison. Callback cũ trở về ngay; callback
409 còn hiệu lực giữ một GET đối chiếu và chờ người dùng adopt, không replay POST.

`ReprocessQueuedConflictTest` dùng ReprocessViewModel/ReprocessRepository/ReviewIo workers
thật và dispatcher Main có hàng đợi kiểm soát. Giữ runnable lỗi đã được worker enqueue rồi
mới invalidate, không mô phỏng bằng delay/sleep hoặc chỉ hủy trước khi worker trả kết quả.
Payload/transport functions trong JVM là controlled, không phải HTTP/network proof.

Trước sửa **7 ca / 6 FAIL**, đúng sáu ca cancel, pause, owner, backend, document, clear bị đổi
thành PREPARING; ca409 còn hiệu lực PASS. Sau sửa **7/7 PASS**: giữ nguyên toàn bộ state,
không thêm verify/GET/probe/POST từ callback cũ, binding mới vẫn IDLE/không khóa context.
Cancel còn manual GET recovery; pause không đọc trước resume và explicit recovery. Positive
control giữ một POST, một preparation GET và một comparison GET, không tự gửi lại.

Validation fresh của correction, cùng macOS13.5arm64/JDK21.0.1/SDK36/toolchain ở trên:

- Full **239/239 JVM**,0failure/error/skip; debug APK/instrumentation APK/lintDebug PASS qua
  cùng lệnh Gradle --offline --no-daemon đã ghi ở phần trước.
- **22/22 native API36 arm64**,63.619s:17Reprocess và5BackendProbe trên APK sửa; kiểm HTTP/
  CAS/auth/CSRF/SQLite cùng conflict/cancel/owner/recovery/no-replay. Bảy queued-callback cases
  mới thuộc JVM; không nhận22native là tái hiện deterministic cùng hàng đợi Main đó.
- **6/6 backend reprocess fixture tests**,1.83s; contracts29/repository200Markdown/diff PASS.
  Dùng lại Python3.14.5 venv task đã sync --locked ở lượt trước; backend/schema không đổi.

Giữ XML/log RED ngoài Git. Lệnh instrumentation đầu báo Unable to find instrumentation info,
chưa chạy test nào. Đối chiếu pm list instrumentation thấy runner rồi gọi lại trên cùng APK,
đạt22/22; không tính lượt chưa khởi chạy vào kết quả. Không đổi assertions/timeouts để che lỗi.

Fixture reprocess runtime riêng loopback18186, synthetic seed và admission/completion controlled,
ocr_executed=false; không chạy Tesseract/OCR thật.76native/17backend ở mục trước là evidence của
ec75fcd, không phải lượt chạy lại trên correction này. Không full backend/native toàn app, release/
API24/real-device/TalkBack/SAF/fullviewer acceptance. CI head sửa và Tuấn re-review cập nhật ở
PR206; tác giả không tự dismiss/approve review, resolve finding thay reviewer hoặc merge.

## Correction R206-02 — đồng bộ pending-export test — 20/12/2026

Tuấn đã VERIFIED_FIXED R206-01 trên head `87ec8477663e3acf287fe12a152edf4349a64d5e`.
R206-02 là race trong NativeReprocessGuardsTest: sau hủy export, session verified/panel xuất
hiện trước khi ReviewViewModel tải lại detail xong. REVIEW_BUSY vẫn khóa nút đúng thiết kế.

Test chụp ReviewTarget trước export; sau cancel, predicate đọc cùng Main frame: session verified/
không busy, không còn ticket, snapshot đúng target, accessVerified và review không busy. Sau đó
chờ đúng một node reprocess-prepare có enabled semantics. Giữ nguyên assertion disabled khi
pending, enabled sau cancel, không POST; cả waitUntil5000ms và outer Timeout90s không đổi.
Không sửa production/navigation lock, thêm sleep hoặc thay assertion bằng kết quả mặc định.

Đối chiếu trên API36arm64/macOS13.5, cùng production APK baseline87ec847 đã cài:

- Test gốc pendingExport chạy riêng **1 ca / 1 FAIL**,5.122s, đúng assertIsEnabled tại dòng49:
  node có tag reprocess-prepare đã xuất hiện nhưng vẫn Disabled.
- Sau sửa, targeted NativeReprocessGuardsTest **2/2 PASS**,12.125s trên cùng fixture có GET
  detail trễ controlled1s. Chỉ cài lại APK test; production APK giữ nguyên. Predicate và mọi
  assertion vẫn nằm trong ngân sách chờ cũ, không retry assertion/test để đạt PASS.
- Full package Reprocess trên fixture chuẩn không thêm latency: **17/17 PASS**,62.352s,
  cùng APK test sửa. Targeted2 là subset của17, không cộng thành19 unique tests.

Latency probe là middleware ASGI tạm ngoài Git, delay1s cho GET /api/v1/documents/{id},
bao gồm GET sau revalidation; không trì hoãn session hoặc POST. Trace8completed detail requests
có minimum elapsed1.005s, chỉ là xác minh fault đã bật, không network performance benchmark.
Fixture latency loopback18186 và fixture suite riêng18188 dùng seed/admission/completion
controlled, ocr_executed=false. Không đổi fixture/backend production hoặc schema trong Git.

Debug APK/instrumentation APK/lintDebug PASS theo các task assembleDebug, assembleDebugAndroidTest,
lintDebug, --offline --no-daemon cùng JDK21/SDK36/toolchain đã ghi. Repository200Markdown/diff
check PASS. Ở mốc native-test/docs `3e7ed09` chưa rerun local JVM/backend;239JVM và các số
backend ở mục trước giữ nguồn/head của chúng. Kết quả CI và bổ sung fixture JVM ngay dưới đây.

Source production Android/backend/contracts giữ nguyên cây87ec847, nên không sửa lại guard
R206-01 đã được reviewer xác nhận. Raw RED/GREEN/trace/build logs ngoài Git. Local là API36arm64,
không claim kiểm lại API36x86_64 của Tuấn, API24/release/real-device/SAF/TalkBack hoặc OCR thật.
PR206/#186 vẫn mở chờ CI head mới và Tuấn re-review R206-02; tác giả không tự resolve/approve/merge.

### Cố định thứ tự fixture JVM sau Android CI — 20/12/2026

[Android CI50514665584](https://github.com/teamfuturetime/document-inteligence/actions/runs/50514665584)
trên3e7ed09 fail2/239 JVM: pause và backend-change trong ReprocessQueuedConflictTest. XML báo
Expected a queued Main callback tại bước capture. Product CI50514665445 cùng head PASS.
Giữ log/XML reports của lượt đỏ ngoài Git, không rerun nguyên head để lấy xanh.

Fixture cũ cho worker trả409 ngay, nhưng suspendCancellableCoroutine có thể hoàn tất inline
trước khi caller suspend; giả định luôn có một callback Main riêng để take không được bảo đảm.
Thêm handshake CountDownLatch: worker báo đã vào send rồi chờ; Main chạy xong bước bắt đầu
submit/caller đã suspend mới cho worker trả lỗi, sau đó capture callback. Finally luôn release
latch. Giữ nguyên7ca, assertions và timeout5s của fixture, không thêm sleep hoặc đổi production.

Fresh full **239/239 JVM**,0failure/error/skip,12s. Stress JUnitCore trên đúng classpath Gradle
**100vòng PASS / 700lượt thực thi cùng7ca** với worker thật; đây là kiểm độ ổn định của fixture,
không là700tests unique hoặc performance benchmark. Helper stress/init script ở ngoài Git.

Native-test và production trees giữ nguyên3e7ed09; bằng chứng targeted2/2 với latency và suite17/17
ở trên vẫn ứng với cùng source/APK native, không nhận là lượt native mới. R206-01 production guard
giữ nguyên87ec847. CI mới của head có handshake được cập nhật ở PR206 cùng request re-review.
