# Review/export regression runbook — Issue #99

Phần #99 ghi lại kiểm thử lịch sử. Với invoice v2 hiện hành dùng thêm mục
[#225 không OCR](#json-v2-không-ocr-225); không cộng các lần chạy/subset trùng nhau.

## Source và phạm vi

Production backend/domain/OpenAPI không đổi. Native tests gọi đúng routes, qua TCP từ Android
emulator tới disposable FastAPI/SQLite và worker Tesseract. Input là development synthetic
`hoa_don_007`, SHA256 `e3aedcd764f7466491623de17437031ecc532a67e0fea2f009a30fadd7898969`;
không đọc gold/holdout hoặc đo accuracy. Xem [test asset provenance](../app/src/androidTest/assets/README.md).

Development base là PR107 `c5adaf8`, chưa tích hợp main; inherited commits không phải đóng góp99.
Chạy native trên đường provider bình thường không chứng minh R107-01 (held input) đã sửa.
Không dùng backend/DB thật. Hai fixture ports bên dưới bind127.0.0.1, accounts/password là synthetic
được khai báo trong harness, tuyệt đối không dùng production credentials. Chọn runtime mới chưa tồn tại.

## Build và tests

Từ `android/`, dùng JDK21/SDK36 và wrapper đã pin theo README:

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleRelease
.\gradlew.bat :app:lintDebug :app:lintRelease :app:testDebugUnitTest
.\gradlew.bat :app:compileDebugAndroidTestKotlin
.\gradlew.bat :app:testDebugUnitTest --tests 'vn.edu.docintel.android.review.*'
```

31 focused JVM tests kiểm null/0/omission, string escaping/bounds, strict revision/export mapping,
HTTP scope/409/no replay, editor state và deterministic lifecycle/stale ACKs. Review IO workers có
bounded concurrency/queue; test held worker kiểm caller timeout trước khi giải phóng gate, không chỉ
kiểm coroutine sau khi provider kết thúc. Source tests là authority về counts khi thay đổi.

## Disposable native fixture

Từ repository root, ở hai terminal độc lập (thay đường dẫn tools/runtime hợp lệ của máy):

```powershell
$taskRepo = (Get-Location).Path
$env:PYTHONPATH = "$taskRepo/backend/src;$taskRepo/pipeline/src"
uv run --project backend --locked python backend/tests/android_session_server.py --runtime runtime/review-auth-new --port 18096
uv run --project backend --locked python backend/tests/android_session_server.py --runtime runtime/review-ocr-new --port 18098 --tesseract '<verified-tesseract>' --tessdata '<verified-pinned-tessdata>'
```

Harness chỉ dành cho test; không thêm vào app production. Xác minh model hashes với
[model lock](../../pipeline/src/document_pipeline/resources/tessdata-lock.json). Native instrumented tests mặc định dùng emulator
`http://10.0.2.2:18098`, Origin `http://localhost:5173`; không đổi release HTTPS policy.
Port18096 cần cho inherited session regressions; không phải OCR fixture. Không reuse DB cũ.

Sau khi emulator API36 boot hoàn tất, từ `android/`:

```powershell
$env:ANDROID_SERIAL = '<own-emulator-serial>'
.\gradlew.bat :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=vn.edu.docintel.android.review.ReviewPanelTest,vn.edu.docintel.android.review.ExportDestinationTest,vn.edu.docintel.android.review.NativeReviewProofTest,vn.edu.docintel.android.review.NativeReviewUiTest'
.\gradlew.bat :app:connectedDebugAndroidTest
```

| Suite | Evidence type | Assertions |
|---|---|---|
| ReviewPanelTest (3) | Controlled gateway, Compose UI | Edit0/null, manual409/no auto-save, confirm dialog/ACK eligibility |
| ExportDestinationTest (3) | Real ContentResolver, synthetic test provider | Exact bytes, denial/invalid destination, held provider deadline |
| NativeReviewProofTest (2) | Real Android TCP/backend/SQLite/OCR | Save/reload/null/0, concurrent-editor409/status CAS, stale confirm/export, cross-owner denial |
| NativeReviewUiTest (1) | Real app UI + backend; controlled output provider | Login/upload/OCR, edit/save/landscape/portrait/recreate/draft, manual conflict, confirm/export and logout hiding |
| ReviewJsonTest (3) | Android JSON reader | Zero/null/string distinctions, duplicate/truncated/trailing/invalid UTF8, response/depth bounds |

The writable provider exists only in the test APK, fixed synthetic cache file and no arbitrary path
resolution. SAF tests validate destination I/O; they do not establish that a human completed the
system DocumentsUI chooser. Native UI test invokes the same export intent/destination methods,
without claiming a manual chooser proof. No fake HTTP is called native evidence.

The output implementation follows Android's [Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files)
and [ContentResolver](https://developer.android.com/reference/android/content/ContentResolver) APIs
(checked2026-12-05): user-chosen content URI, cancellation signal, owned descriptor/stream closed.
No broad storage permission, arbitrary filesystem output or automatic share is introduced.

Initial local runs (Windows11/JBR21.0.10/API36x86_64/Emulator36.5.11/WHPX,
Tesseract5.5.0.20241111 with pinned vie/eng):74JVM (31review) and74instrumented (12review) tests
executed PASS,0skip, including native backend tests. Additional native landscape/portrait plus
Activity recreation check PASS.64existing backend product/auth/ownership regressions PASS.
Debug/unsigned-release builds and debug/release lint PASS. Full quality/CI results are tracked in
[PR110](https://github.com/teamfuturetime/document-inteligence/pull/110), separately from these runs.
Local XML/logs remain ignored in task runtime; CI currently executes JVM and compiles instrumented
tests, not emulator/native backend. No real-device/API24/production HTTPS/TalkBack conformance claim.

## Handoff #100

Reuse the above suites and exact SHA/tool/model receipts. Add integrated-main full acceptance only
after105/106/107 and99 are reviewed/integrated, R107-01 fixed and independently verified. Exercise
manual DocumentsUI save/cancel, process death, accessibility/large text and actual target devices.
Do not count this scoped99 evidence as #100 completion. No save/confirm is automatically repeated;
unknown ACK requires GET comparison, user decision then a new explicit action.

## JSON v2 không OCR (#225)

`backend/tests/android_invoice_export_server.py` là fixture test-only, bind
127.0.0.1, real FastAPI/session/CSRF/SQLite. Dữ liệu invoice v2 và application v1
được seed rõ `controlled_fixture=true`, `ocr_executed=false`; không đọc gold,
không chạy model hoặc gọi Google. `/api/v1/__export225/last/{id}` giữ response gốc
trong RAM theo owner để so byte equality; control hold cũng bắt buộc session/CSRF.
Không đưa các route này vào production. Dùng một backend/runtime riêng mỗi API.

Từ root, ở các terminal riêng, dùng runtime chưa tồn tại:

```powershell
uv run --project backend --locked python backend/tests/android_invoice_export_server.py --runtime runtime/export225-new --port 18190
uv run --project backend --locked python backend/tests/android_invoice_server.py --runtime runtime/export225-alternate-new --port 18191
```

Cài hai APK debug/test trên emulator dành riêng theo README, rồi chạy chọn lớp:

```powershell
adb -s '<own-emulator-serial>' shell am instrument -w -r -e class 'vn.edu.docintel.android.invoice.InvoiceExportDocumentsTest,vn.edu.docintel.android.invoice.InvoiceExportWireTest,vn.edu.docintel.android.invoice.InvoiceExportResponseRaceTest,vn.edu.docintel.android.invoice.InvoiceExportRowLimitsTest' -e invoiceExportBaseUrl http://10.0.2.2:18190 -e invoice224BaseUrl http://10.0.2.2:18190 -e invoiceProofBaseUrl http://10.0.2.2:18191 -e expected_api 36 vn.edu.docintel.android.test/vn.edu.docintel.android.acceptance.AcceptanceTestRunner
```

Đổi expected_api thành 24 khi chạy API24; không dùng kết quả API này thay API kia.
`InvoiceExportChooserRecreationTest`, `InvoiceExportChooserOwnerTest`,
`InvoiceExportChooserBackendTest`, `InvoiceExportChooserRevisionTest`,
`InvoiceExportChooserExpiryTest` và `InvoiceExportV1CompatibilityTest` cũng dùng
actual AppShell/Library/DocumentsUI, đọc lại URI mới và xóa đúng file test sở hữu.
Không inject ActivityResult. Chọn rõ source runtime/port trước mỗi lần chạy.

`InvoiceExportIoFailureTest` dùng actual HTTP nhưng provider lỗi được kiểm soát;
không gọi đó là actual DocumentsUI. Probe held response/cancel xác minh caller
hoàn tất trước release; late descriptor phải có open/close receipt và không ghi
JSON sau timeout. Các controls dùng dispatcher trong JVM không phải native HTTP.

Với layout, đặt font scale trên AVD riêng, lưu raw font/rotation/IME trước thay
đổi; dùng `-e editorLandscape true -e editorFontScale 1.3 -e editorTheme dark` cho
`InvoiceExportDocumentsTest`, `InvoiceExportPanelTest`, `InvoiceRevisionUiTest`,
`InvoiceComparisonPanelTest`, `InvoiceEditorTest`. Activity phải tự xác nhận
configuration thực tế. MainActivity giữ theme preference hiện có; tham số dark
chỉ áp dụng các controlled Compose panels hỗ trợ nó. Receipt phải hiển thị được
và đúng hash, không chỉ tồn tại trong ViewModel. Khôi phục đúng raw settings,
kể cả key vốn absent/null, rồi đọc độc lập hai lần. Lưu failed attempts riêng.

Trên Windows dùng canonical serial `emulator-NNNN` cho Gradle
`:app:connectedDebugAndroidTest` và chọn `ANDROID_SERIAL` như README. TCP serial
chứa `:` có thể gây UTP `Invalid file path` trước khi chạy test; đó là execution
0 tests, không phải PASS hoặc product failure. Không đổi Gradle/toolchain pins.

Không diễn giải scoped export/native tests thành Google live, OCR quality,
full #227/#100, API24/API36 toàn ứng dụng, release, real-device hoặc TalkBack
acceptance. Các subset font130/landscape overlap test identities cơ bản.
