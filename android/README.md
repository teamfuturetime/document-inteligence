# Android client

[Google run history/reprocess #226](docs/google-run-history.md): actual metadata, fresh consent và GET-only recovery.

[Google upload](docs/google-upload.md) và [consent](docs/google-consent.md) áp dụng theo từng thao tác khi backend hỗ trợ. Xem [kiểm thử Android](../docs/testing/android-google-227.md). Android lưu JSON, các báo cáo nhị phân dùng web.

[DocumentDetail invoice v2 #219](docs/invoice-v2.md): typed machine/edits mapping, row identity và cổng ghi trước editor đầy đủ.
[Persisted JSON v2 export #225](docs/invoice-v2.md#json-export-v2-225): đối chiếu đủ header/items, session/revision và lưu nguyên bytes qua DocumentsUI; [native runbook](docs/review-export-testing.md#json-v2-không-ocr-225).
[Lỗi tải/ghi export #287](docs/export-failure-stages.md): thông báo theo giai đoạn, không replay và cảnh báo tệp có thể đã tồn tại.
[Provider readiness #218](docs/google-readiness.md): Local và Google theo loại tài liệu,
capabilities và session đã xác minh; interface bàn giao #221/#222.
[PaddleOCR profile #283](docs/paddle-profile.md): đọc readiness/capabilities và tài liệu
đã lưu. [Local Paddle admission #285](docs/local-paddle-admission.md): cùng gate
cho upload/chạy lại, tách input bounds khỏi GET recovery; ghép UI/provenance theo #284.
[Local engine provenance #284](docs/local-engine-provenance.md): engine/version của từng run, nhãn yêu cầu và profile hiện tại tách biệt.

[Chẩn đoán kết nối an toàn #289](docs/connection-diagnostics.md): metadata chỉ đọc, gắn với lượt xác minh hiện tại; không thông tin tài khoản/tài liệu.

Theme preference Light/Dark/System: [Issue187 behavior and focused native tests](../docs/testing/android-theme-preference-187.md).

**Đối chiếu GitHub ngày 10/12/2026:** upload/status [#107](https://github.com/teamfuturetime/document-inteligence/pull/107)
và review/export [#110](https://github.com/teamfuturetime/document-inteligence/pull/110) đã merge vào main.
Session và correction R106-01 được kế thừa qua lịch sử các PR này; [#106](https://github.com/teamfuturetime/document-inteligence/pull/106)
còn mở để chốt lịch sử/review, không phải dấu hiệu main chưa có session.
Native acceptance [#108](https://github.com/teamfuturetime/document-inteligence/pull/108)
đã đồng bộ main `37408b3`, còn chờ review/tích hợp. Reviewer: **Tuấn (`tuanqtb123-creator`)**.

Evidence lịch sử của source8aeddbf:78JVM/88native, system DocumentsUI/null/reload/409/confirm,
10vòng subset6ca và font130%2ca PASS riêng, cùng host process-death probe; không cộng vào88ca.
Đây không phải kết quả mới trên main. Packet session/recovery sau tích hợp theo
[#121](https://github.com/teamfuturetime/document-inteligence/issues/121), packet UI của Tuấn theo
[#122](https://github.com/teamfuturetime/document-inteligence/issues/122), tổng hợp tại #100.
Không gọi local/branch PASS là nghiệm thu main hoặc issue100 Done.
Runbooks: [session](docs/session-native.md), [upload/status](docs/upload-status.md),
[native acceptance và phần pending](docs/native-acceptance.md). Các mốc bootstrap/picker bên dưới
ghi phạm vi và evidence từng lát cắt; trạng thái merge thực tế vẫn theo GitHub.

Khu vực Android trong monorepo theo yêu cầu owner04/12/2026. Web ở `frontend/`,
backend/domain ở `backend/`, OCR ở `pipeline/`; API chuẩn ở [contracts](../contracts/README.md).
Android là client gọi backend, không mang Tesseract/models hoặc gold vào APK.

**Trạng thái:** bootstrap #95 đã tích hợp qua [#103](https://github.com/teamfuturetime/document-inteligence/pull/103).
Lát cắt #97 riêng thêm Photo Picker/preview PNG/JPEG; session/upload/review nằm ở các dependency sau đó.
[Photo Picker và proposed handoff #98](PHOTO-PICKER.md) ghi rõ URI/stream ownership, limits và lifecycle.
PR #105 của97 đã được congtri2103 approve và Tuấn merge05/12; build97 riêng không thay acceptance100.

## Làm việc song song

- Tuấn: #95 khung/build → #97 Photo Picker/preview → #99 review/null/CAS/export UI.
- Trí: #96 kết nối/session proof → #98 upload/status/API → #100 nghiệm thu Android.
- PR Android của Trí: Tuấn review. PR Android của Tuấn: Trí review, kể cả session proof và
  nghiệm thu. Không dùng approve của chính tác giả hoặc agent giả tài khoản reviewer.
- Chờ từng người xác nhận nhận việc trên issue. Một task chính đang code; review chéo có
  thể song song. Owner tự chuyển Ready khi bản tích hợp đủ checks, không tự merge.

Cha [#94](https://github.com/teamfuturetime/document-inteligence/issues/94), điều phối #40.
[Xem phân công và API/transport gates](../docs/team/android-delivery.md).

Phần nghiệm thu sau tích hợp được chia thành session/upload/recovery của Trí (#121) và
picker/review/export UI của Tuấn (#122), review chéo và tổng hợp ở #100.
[Matrix, source gate và runbook #121](../docs/testing/android-session-recovery-121.md)
phân biệt phần chuẩn bị với kết quả native trên main; các dependency chưa tích hợp vẫn block
việc chạy nghiệm thu. Phân công reviewer không có nghĩa đã nhận hoặc approve.

## Bước kết nối đầu tiên

Backend tiếp tục bind loopback trên máy phát triển, emulator trên cùng máy dùng
`10.0.2.2:<port-backend>`. Native client không có browser CORS enforcement nhưng backend
vẫn kiểm Origin/CSRF/session; không coi bỏ CORS là xác thực mobile.
Backend hiện login đòi Origin allowlisted và X-Requested-With, session dùng cookie+CSRF;
Secure-cookie/HTTP debug cần proof #96. Không hứa session dùng được qua HTTP emulator
trước khi kiểm chứng. Không bỏ TLS validation hoặc nới auth để demo.

Tách cấu hình debug/release; HTTP chỉ ngoại lệ debug có phạm vi sau review. Release dùng
HTTPS. Điện thoại thật, LAN/public bind, camera, background upload và offline editing
chưa nằm lát cắt đầu; phải có scope/proof riêng. Dùng synthetic/sample hợp lệ.

## Ranh giới dữ liệu và nghiệm thu

Upload raw PNG/JPEG bytes theo OpenAPI (không mặc định multipart), data_origin đúng và
Idempotency-Key ổn định cho retry cùng operation. 202 là accepted, chưa phải OCR hoàn tất.
Readiness/capabilities và polling bounded/cancel; không tự replay write sau đổi account.
Prediction tách review; reviewed null là xóa; run/revision/status CAS và 409 comparison;
confirm/export từ revision persisted, không dùng state UI làm nguồn JSON chuẩn.

Mock UI/API phải gắn nhãn; native backend/emulator/thiết bị thật ghi riêng. Android có thể
phát triển trước candidate OCR cuối; quality target và nghiệm thu OCR/web vẫn theo #76/#84/#85.
Không coi app build hoặc fixture pass là OCR benchmark.

## Repo và công cụ

Bootstrap #95 dùng `android/app/`, Gradle wrapper và version catalog; không tách thêm repo.
Lớp UI/state, data/API/session và domain/client models có ranh giới trong một app module
trước; chưa tạo nhiều Gradle modules khi chưa cần. Trí/Tuấn thống nhất interface selected
input và state/error trước ghép, dùng generated contract hoặc mapping có drift checks.
Không sửa bản generated backend bằng tay, không thêm backend/mobile schema cạnh tranh.

Không commit local.properties, SDK, .gradle, build/APK, keystore/password, token, DB/uploads
hoặc ảnh người dùng. CI Android ở bootstrap phải được kiểm thực, không bỏ/giảm Product checks
hiện hành; mọi trạng thái chưa chạy ghi Pending/Blocked.

Nguồn: [Emulator networking](https://developer.android.com/studio/run/emulator-networking-address),
[Network security](https://developer.android.com/privacy-and-security/security-config),
[Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker).

## Toolchain đã kiểm chứng

| Thành phần | Pin |
|---|---|
| JDK chạy Gradle | 21.0.10 (local JBR, CI Temurin) |
| Java/Kotlin bytecode | 17 |
| Gradle / AGP | 8.13 / 8.13.2 |
| Kotlin / Compose compiler plugin | 2.3.10 / 2.3.10 |
| Compose BOM | 2025.12.01 |
| Activity / Core | 1.12.1 / 1.17.0 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 24 |
| SDK Build Tools | 35.0.0 |

Pins tập trung tại `gradle/libs.versions.toml` và `app/build.gradle.kts`; không dùng `+`.
minSdk24 là phạm vi Android7+ cho bootstrap, không hứa đã kiểm mọi thiết bị/OS hỗ trợ.
JDK25 mặc định của máy không phù hợp Gradle8.13; đặt JDK21 riêng cho terminal/IDE project.
Không commit đường dẫn JDK/SDK cá nhân. Không cần cài global Gradle hoặc NDK.

Nguồn kiểm 04/12/2026: [AGP compatibility](https://developer.android.com/build/releases/agp-8-13-0-release-notes),
[Kotlin Gradle compatibility](https://kotlinlang.org/docs/gradle-configure-project.html),
[Compose compiler](https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler),
[Compose BOM](https://developer.android.com/develop/ui/compose/bom),
[Gradle Java compatibility](https://docs.gradle.org/current/userguide/compatibility.html).

## Wrapper provenance

Wrapper tạo bằng distribution Gradle8.13 đã đối chiếu checksum HTTPS chính thức,
không copy JAR từ nguồn không rõ. `gradlew` có executable bit; scripts/JAR/properties được track.

| File | SHA256 chính thức |
|---|---|
| gradle-8.13-bin.zip | `20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78` |
| gradle-wrapper.jar | `81a82aaea5abcc8ff68b3dfcb58b3c3c429378efd98e7433460610fecd7ae45f` |

`gradle-wrapper.properties` đặt `distributionSha256Sum`, kiểm URL và network timeout.
Nguồn: [Gradle checksums](https://gradle.org/release-checksums/),
[wrapper verification](https://docs.gradle.org/current/userguide/gradle_wrapper.html).

## Setup và kiểm tra từ checkout sạch

Cần JDK21, Android SDK platform36/build-tools35.0.0/platform-tools. Android Studio là lựa chọn
tiện lợi, không bắt buộc cho command line. Dùng SDK Manager hiện có để cài đúng packages;
SDK license phải được chấp nhận hợp lệ trước build. Không cài lại SDK đã hoạt động.
Chạy tại repository root, thay placeholders bằng đường dẫn cài thật:

```powershell
$env:JAVA_HOME = '<JDK21>'
$env:ANDROID_HOME = '<Android-SDK>'
$env:GRADLE_USER_HOME = '<task-cache-on-a-drive-with-space>'
cd android
.\gradlew.bat --version
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebugAndroidTest
```

macOS/Linux dùng `./gradlew` với cùng task names. Build tools/dependencies được lấy từ repositories
Google/MavenCentral/Gradle Plugin Portal; cần mạng cho lần resolve đầu. SDK/JDK/cache/build outputs
có thể đặt trên ổ nhiều dung lượng (ví dụ E: trên Windows); profile/adb metadata vẫn có thể dùng C:.
Không sửa JAVA_HOME/PATH toàn hệ thống. Có thể dùng `local.properties` để chỉ SDK, nhưng file này
phải nằm ngoài Git. APK debug: `app/build/outputs/apk/debug/app-debug.apk`.

Lint giữ `warningsAsErrors` và `abortOnError`. Chỉ ba nhóm nhắc upgrade
`AndroidGradlePluginVersion`, `GradleDependency`, `NewerVersionAvailable` là informational,
vẫn có trong report vì pins tương thích đã được chọn có chủ đích. Không dùng baseline/suppress
để che code/security issues. Reports: `app/build/reports/lint-results-debug.html` và
`app/build/reports/tests/testDebugUnitTest/index.html`.

## Emulator và UI tests

Tạo AVD riêng bằng Device Manager/avdmanager với image AOSP API36 x86_64 trên Windows x64,
bật hardware virtualization/WHPX. Kiểm dung lượng và checksum nguồn SDK trước tải image;
không xóa AVD/cache hoặc di chuyển SDK của người khác. Trên host kiến trúc khác chọn image phù hợp;
không coi x86_64 image là chạy được trên mọi host.

Khởi động AVD, đợi boot hoàn tất. Chỉ định emulator dành cho task bằng `ANDROID_SERIAL`
nếu có nhiều thiết bị; không đưa identifiers của thiết bị người dùng vào Git/log công khai:

```powershell
adb devices
$env:ANDROID_SERIAL = '<task-emulator-serial>'
cd android
.\gradlew.bat :app:installDebug
.\gradlew.bat :app:connectedDebugAndroidTest
```

Mở Document Intelligence từ launcher: title, thông báo chưa kết nối backend, nút Thông tin
ứng dụng; dialog hiển thị build version và sống qua activity recreation. UI dùng heading semantics,
scroll/safe drawing insets và Material controls; không claim WCAG hoặc screen-reader conformance toàn app.

Evidence local của #95: Windows11/JBR21.0.10, SDK36/BuildTools35, AOSP API36x86_64 image revision2,
Emulator36.5.11/WHPX; debug build/lint PASS, 3 JVM tests và 4 instrumented tests PASS.
App được cài/mở native, screenshot/hierarchy giữ ngoài Git trong task runtime.
Instrumented tests kiểm heading/disconnected state, dialog open/close, recreation và no-INTERNET/
backup opt-in/cleartext. Không có backend/real-device/OCR E2E run trong #95.

## CI và handoff

[Android CI](../.github/workflows/android.yml)
độc lập với Product CI; PR/main chỉ kích hoạt khi thay Android/workflow, có manual dispatch.
Job pin immutable Action SHAs, JDK/SDK, validate wrapper trước build, PR cache read-only,
SDK riêng trong runner temp chỉ cài platform36 (không kế thừa platform mới từ runner image),
assembleDebug/lintDebug/testDebugUnitTest/assembleDebugAndroidTest và reports giữ7ngày.
Job không chạy emulator: compile UI tests không phải instrumented PASS trên CI.
Kết quả CI exact-head xem tại PR #95; local PASS không thay cho GitHub run đã được kiểm.
Không đổi required checks/branch protection, signing release hoặc Play deployment.

#96 tiếp tục session/transport proof, không có HTTP client/baseURL/INTERNET permission từ bootstrap.
#98 tiếp tục raw upload/status sau session proof #96, phối hợp proposed selected-input contract của #97.
MainActivity chỉ host Compose; `ui/` chứa shell/theme/picker, `selection/` chứa rules/reader/ViewModel.
`AppVersion` là metadata thuần Kotlin; dialog About dùng `rememberSaveable`, selected image dùng ViewModel
vì có async IO. Không kế thừa controlled-provider tests như native upload/OCR evidence.

## Photo Picker #97 — chạy và kiểm thử

Từ shell nhấn **Chọn ảnh PNG/JPEG**. Picker hệ thống cho chọn một ảnh; PNG/JPEG được kiểm qua
ContentResolver, signature/MIME, actual5MiB và16Mpixel. Preview có sampling/EXIF; nút **Đổi ảnh**
và **Bỏ lựa chọn** không gửi dữ liệu. Cancel picker giữ selection. Rotation/recreation giữ ViewModel;
process restart trở về chưa chọn. Resume revalidate URI; quyền mất hiển thị lỗi và cho chọn lại.
Không cần READ_EXTERNAL_STORAGE/READ_MEDIA_IMAGES hoặc INTERNET. Không lưu Bitmap/URI vào Bundle,
không persist URI permission. Xem [chi tiết lifecycle và giới hạn](PHOTO-PICKER.md).

Dependency bổ sung pin Lifecycle2.10.0, coroutines1.10.2, ExifInterface1.4.2; Activity/toolchain giữ nguyên.
Lệnh dưới chạy từ `android/` với môi trường JDK/SDK đã nêu ở trên:

```powershell
.\gradlew.bat :app:assembleDebug :app:lintDebug :app:testDebugUnitTest
.\gradlew.bat :app:compileDebugAndroidTestKotlin
$env:ANDROID_SERIAL = '<task-emulator-serial>'
.\gradlew.bat :app:connectedDebugAndroidTest
```

Evidence local #97 trên Windows11/JBR21.0.10/AOSP API36x86_64/Emulator36.5.11/WHPX:
20JVM tests và24instrumented tests PASS, không skip; lint PASS. Instrumented gồm12reader cases,
3ViewModel race/revocation cases,5Compose picker-state/recreation/rotation/recovery cases và4shell regressions.
Providers nằm trong test APK, chỉ xuất ảnh synthetic; dùng Java platform-only vì process provider không
có Kotlin runtime của target APK. Security injection đặt ở query/read: getType có thể nuốt exception.
Private provider kiểm denial giữa UID thật; controlled source/provider không phải system picker proof.

Kiểm native picker riêng trên cùng API36: mở/cancel khi Empty, PNG preview, cancel giữ PNG,
replace bằng JPEG, landscape/portrait giữ selection, clear và force-stop/relaunch trở về Empty.
Ảnh synthetic seed qua MediaStore; screenshots/hierarchies/logs giữ ngoài Git tại runtime task #97.
UI capture phải đợi root ổn định và kiểm dump thành công, không đọc XML cũ khi UiAutomator báo lỗi.
CI Android vẫn build/lint/JVM và compile instrumented tests; không chạy emulator trên CI.
Exact-head run/URLs và reviewer request ở [PR #105](https://github.com/teamfuturetime/document-inteligence/pull/105).
Evidence riêng97 không claim API24 fallback/real device/screen-reader hoặc full backend/OCR E2E;
xem [acceptance100](docs/native-acceptance.md) cho native workflow đã ghép.

## Review và persisted export #99

Sau khi đăng nhập, chọn ảnh và OCR hoàn tất, phần **Đối chiếu và lưu bản sửa** đọc
revision từ backend. Mỗi trường phân biệt prediction, reviewed decision đã lưu, effective value
và local draft. **Xóa giá trị (null)** cần xác nhận ý định nhưng chưa gửi write; **Lưu bản sửa**
mới PUT changed fields. Xóa khác bỏ quyết định review, empty string và số0.

409 hoặc ACK chưa rõ không tự gửi lại write: đọc latest và so sánh bản gốc/local/server.
Chọn giữ local chỉ đổi base revision/status; cần nhấn Lưu lần nữa. Run khác không nhận draft cũ.
Confirm chỉ bật với revision persisted hợp lệ, không có local draft/conflict; save bản confirmed
cần xác nhận mở lại thành draft. **Lưu JSON từ backend** dùng Android CreateDocument, revalidate
session/revision rồi giữ nguyên bytes server. File đã chọn là bản sao do người dùng chủ động lưu;
logout không xóa file đó. Lỗi provider/cancellation có thể để lại file rỗng hoặc một phần.

ViewModel giữ draft trong RAM qua Activity recreation, không lưu JSON/credentials trong SavedState.
Background ẩn dữ liệu, hủy request; foreground chỉ đọc lại sau xác minh phiên. Đổi owner/backend/
document bỏ context cũ. Process death mất draft/ticket xuất chưa hoàn tất. Không tự replay save,
confirm hoặc file write khi resume. Không thêm permission, network exception hay dependency pin.

Xem [contract, CAS và ownership](docs/review-export.md) và [native test runbook](docs/review-export-testing.md).
Correction112/114 đã theo PR110 vào main. Callback phải pause rồi refresh session, giữ
destination pending và chỉ bind/read/export khi Activity RESUMED. PR114 có regression
RED/GREEN lịch sử; approval/tích hợp không thay nghiệm thu main #121/#122/#100.
Xem [report lịch sử](../docs/reports/android-acceptance-export-result-2026-12-06.md).
Review approval của99 không cấp quyền merge trước dependency hoặc nghiệm thu Issue100.

## Source image/evidence data #185

Data layer authenticated source PNG, frame/spans mapping, bounded IO/decode và owner/lifecycle
gates cho viewer #188/#189: [integration contract và native source runbook](docs/source-evidence.md).
Đây là data-only API; chưa gắn viewer/overlay UI. Hướng dẫn phân biệt controlled wire/decoder
controls với native Android→backend image/session proof, không nhận là nghiệm thu OCR.

## Thư viện tài liệu #182

Sau xác minh phiên có thể xem danh sách phân trang và mở lại persisted review không cần upload.
[Flow, navigation/lifecycle gates và native library proof](docs/document-library.md); filters #183,
history #184 và reprocess #186 là các lát cắt tiếp theo. Không nhận seeded review proof là OCR.

## Chạy OCR lại tài liệu #186

Sau khi mở tài liệu thư viện, prepare đọc latest/readiness rồi yêu cầu xác nhận trước một POST
CAS. 202 được theo dõi bằng GET;409/unknown ACK chỉ đọc và đối chiếu, không tự gửi lại.
[Flow, context/lifecycle gates và phạm vi controlled proof](docs/document-reprocess.md).

## Lịch sử tài liệu #184

Panel chỉ đọc runs/events của document hiện tại, có run ID/revision/timezone và latest theo
detail đang mở. [Flow, giới hạn và native history proof](docs/document-history.md). Không sửa
run cũ, rollback, lưu review hoặc chạy OCR khi xem lịch sử; phụ thuộc thư viện #182.
## Bộ lọc thư viện #183

Chọn loại/trạng thái để truy vấn trên toàn backend, bỏ lọc, refresh giữ lựa chọn và sửa offset
trang cuối có giới hạn. [Hành vi, lifecycle và native fault proof](docs/document-filters.md).
Lọc không thay review đang mở hoặc gửi write; phụ thuộc thư viện #182.
