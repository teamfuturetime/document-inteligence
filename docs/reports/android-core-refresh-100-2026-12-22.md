# Android core E2E refresh và bàn giao #100 — 22/12/2026

Trí (`congtri2103`), có Codex hỗ trợ. **Core refresh sẵn sàng review; #100 chưa được nghiệm thu tổng thể.** Reviewer dự kiến Tuấn (`tuanqtb123-creator`); Leader `canhtungdz` quyết định acceptance của #100. Đây là kiểm chứng lại phạm vi core đã đóng băng, không phải chứng nhận toàn bộ tính năng hiện nay.

## Checkpoint integration cuối — source f080d5c7

Đã ghép main `b90ecb1ce702c9021cec83dfa2859e2c5121d1f4` (PR312/export #287) vào cùng nhánh, không rebase/reset. Execution source sạch **`f080d5c7b60a2238cee77f170841e26852d98563`**; production Android tree `d9e6553977d2eba1498810f8747d98f7427441ec` bằng main b90ecb1c. Các checkpoint bên dưới giữ nguyên attribution lượt đầu, không phải số cộng dồn.

- Clean debug/test APK build và lintDebug PASS, **457/457 JVM PASS**, 0fail/error/skip.
- Chạy lại cùng 16 classes: **25/25 unique native methods PASS**, 98.339s, 0fail/error/skip, actual API36 ARM64/system picker/DocumentsUI/Tesseract như phạm vi bên dưới. Dùng **hai runtime mới** cho session/native; không dùng DB của lượt đầu. Lượt integration có delta PR312, không tuyên bố full regression mọi tính năng export #287.
- P01 host force-stop/new-PID riêng PASS: **2593→2666**, RAM cleared/export unavailable; counts `documents=16,runs=16,revisions=31,events=59` trước/sau giữ nguyên trong2s; fingerprint `77129ee35b8868e966ea2e5fe104ba151965f60ee8d115e97e6f9d66f7cafaae`. Không cộng P01 hay 25 ca lượt đầu vào25ca này.
- Contracts29 và repository251 Markdown files PASS; settings restore/read-back hai lần, firewall disabled/package allow, MediaStore/Downloads rỗng; đã dừng đúng emulator và hai backend integration.

| Integration APK | Bytes | SHA-256 |
|---|---|---|
| app-debug.apk | 11886688 | `3acad2ac89e2a6cf091cdbed1da2e9400503dc6bb1d5ecf42f3bbb5441390f43` |
| app-debug-androidTest.apk | 2010875 | `9d38cf92fa96423cfb4d35d674b2bb37fe50bd328049ca6690fe3475f1fe0374` |

Private integration ZIP `android100-core-integration-api36-20261222.zip`:164entries,13806630bytes, SHA256 `afeca5a480b2df49f5deb54adcd71ad721b79685fc66ffe40b54d93a207df708`; manifest SHA256 `d3132134b2a3261d4b27975596e2d72ce1516a1742f9ef3bd70d6bd0ff9e25fe`. Đã kiểm CRC, exact entries và mọi size/hash; chưa được reviewer kiểm độc lập. Có thêm packet lượt đầu174entries bên dưới để giữ causal failed attempts. Source/APK/commands/methods/P01/cleanup từng lượt tách trong receipt; không public-upload raw packet.

Hai runtime integration: `/private/tmp/issue100-integration-session-20261222` (18096) và `/private/tmp/issue100-integration-native-20261222` (18098). Lệnh giống lượt đầu nhưng process-death dùng native runtime integration và output riêng. Final docs-only commit giữ runtime/test source bằng f080d5c7; exact-final-head CI và merge status ghi trên [PR317](https://github.com/teamfuturetime/document-inteligence/pull/317). Tuấn aggregate review/raw review và Leader #100 vẫn pending.

## Nguồn và quyết định kế thừa

Execution source sạch `d4d60670272b7710de687033c0abb2c6cd4f2813`, base main `898edb259028a99ca084a3a1cf646190aa923b82`. Commit execution chỉ sửa helper chờ system DocumentsUI trong test. Tree `android/app/src/main` bằng base: `9d7f214abc3dc81677ab6746df5f95670965769e`. Các commit báo cáo tiếp theo không phải execution SHA; xem receipt cho attribution chính xác.

Trong lúc đóng gói, main tiến lên `b90ecb1ce702c9021cec83dfa2859e2c5121d1f4` qua PR312 (#287 export failure stages). Thay đổi này có production Android và fixture/workflow delta; lượt đầu d4d60670 không bao gồm delta đó. Checkpoint f080d5c7 phía trên đã ghép và chạy lại, thay cho blocker integration của lượt đầu.

Aggregate lịch sử main `59ef789559f48ed98099d7962ea881ce3cac50d0` không thể đại diện main hiện tại: trong tám subtree android/backend/pipeline/scripts/contracts/configs/data/.github, chỉ configs còn giống. OID từng tree nằm trong [receipt](../evidence/android-core-refresh-100-2026-12-22.json). Giữ lịch sử và công tác của tác giả gốc, không cộng lại số test packet cũ vào refresh này.

- [#121 đã được Leader chấp nhận và đóng](https://github.com/teamfuturetime/document-inteligence/issues/121#issuecomment-7920586310), 21/12/2026; packet gốc execution `6f9ffb3d0649d64d325d3e3e4c6ac6c7cc57ad96`, PR172.
- [#122 đã được Leader chấp nhận và đóng](https://github.com/teamfuturetime/document-inteligence/issues/122#issuecomment-7696280165), 14/12/2026; packet gốc execution `42aa080` (prefix lịch sử), PR143. Caveat attribution font và ZIP-container hash chưa được Trí xác minh độc lập vẫn giữ. Lượt này không tái xác minh ZIP lịch sử đó.
- Hai quyết định trên không thay aggregate review và quyết định đóng #100. Phần này vẫn pending.

## Lỗi harness và kiểm chứng nhân quả

Lượt đầu trên main: nhóm E2E 7 ca có 6 PASS/1 FAIL ở lần chờ DocumentsUI đầu; nhóm recovery riêng 18/18 PASS. Không có bằng chứng ANR trong event log. Probe giữ nguyên app cho thấy sau click, request/launch đã có nhưng `LaunchedEffect` chưa chạy: Compose clock 8320, `launched=false`, active window là app. Sau `compose.waitForIdle()`: clock 8400, `launched=true`, active `com.android.documentsui`. Chỉ thêm wait ở lần click đầu khiến probe đi qua chooser đầu rồi mắc ở chooser thứ hai.

Helper cũ dùng vòng ngủ OS, không tiến Compose test clock cho correlated launcher hiện tại. Bản sửa dùng `compose.waitUntil(15_000)` trong chính helper; giữ nguyên deadline 15 giây, exact filename/system window/writable-root oracle, mọi assertion và các thao tác UI thật. Không đổi production, bỏ assertion hay gọi tắt export. Focused DocumentsUI 1/1 PASS trước clean rebuild; không cộng probe/focused/recovery lặp vào 25 ca canonical.

## Execution lượt đầu d4d60670 và phạm vi

| Kiểm tra trên execution SHA | Kết quả và ý nghĩa |
|---|---|
| Clean debug build, test APK, lintDebug, JVM | 447/447 JVM PASS; 0 failure/error/skip |
| Canonical native, 16 classes | 25/25 unique methods PASS; 0 failure/error/skip; API36 ARM64 |
| Host process-death riêng | PASS; không tính vào JUnit; PID 3694 → 3771 |
| Contracts/repository | 29 contracts và repository check trên249 Markdown files trước thêm report PASS; docs checks sau thêm report: 250 Markdown files/29 contracts PASS |

Native suite gồm actual system Photo Picker PNG/JPEG → backend HTTP/auth/SQLite → Tesseract thật; review machine/null/zero/save/reload, manual CAS409/confirm, actual system DocumentsUI cancel/save/bytes/identity/revision/logout retention; expired/revoked sessions/foreign-owner isolation; actual package network denial trước POST và lúc GET/reconnect không replay. Timeout, lost/late ACK, delivery và STARTED/result/RESUME có controlled admission/scheduler/gateway/provider theo từng test. Không gọi các controlled provider là system DocumentsUI, hay mock là native. Danh sách đủ 25 method và lệnh `am instrument -w -r -e class ...` nằm trong receipt.

Các ca UI/system picker/DocumentsUI riêng biệt; không tuyên bố một người đi liên tục một luồng. Input synthetic/development007, JPEG được tạo từ fixture; test kiểm tra selected/source bytes. Không đọc gold hoặc đo chất lượng OCR. Runtime mới khi bắt đầu task, sau đó được tái sử dụng giữa initial/probe/canonical; ca kiểm thử dùng document riêng và per-test baselines. Không tuyên bố canonical bắt đầu với SQLite rỗng.

P01 host driver chuẩn bị draft/selection/session trong RAM, force-stop thật rồi xác minh PID mới. RAM session/selection/upload/review bị xóa, export không khả dụng. Trong cửa sổ hai giây, counts giữ `documents=34,runs=34,revisions=70,events=131`; selected-document fingerprint giữ `69df58ff2ce97354f092d751c5ae1ef0130bb87c98d7e125168d7520afd005dc`. Đây là quan sát hữu hạn, không khẳng định server-session revocation. Prepare runner bị kill có chủ ý; không gọi stdout crash đó là một JUnit PASS.

## Môi trường và tái lập

macOS13.5 ARM64, JDK21.0.1, Gradle8.13, SDK36 rev2/build-tools35.0.0; emulator36.1.9/AOSP36 ARM64, AVD task riêng `pr100refresh36`, 2core/2048MiB,1080×1920/dpi420,userdata6GB. Backend Python3.14.5 qua `backend/tests/android_session_server.py`: session port18096 và native port18098, runtime tách riêng, Gemini disabled. Native server dùng Tesseract5.5.2 Mach-O ARM64 và cached tessdata_fast lock revision `87416418657359cb625c412a48b6e1d6d41c29bd`; không tải model.

| Artifact | SHA-256 |
|---|---|
| vie.traineddata | `79df64caf7bcfb2a27df5042ecb6121e196eada34da774956995747636d5bfa1` |
| eng.traineddata | `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2` |
| Input PNG development007 | `e3aedcd764f7466491623de17437031ecc532a67e0fea2f009a30fadd7898969` |
| Debug APK,11861624bytes | `2be93a7d8117cb58563103513bdb47c8603bf5c55fbcf6724d5d7271d71c2b15` |
| Test APK,1985243bytes | `30d2777df697c194364e789a2aa85d112928f740fea2d567d50f214380d2f2f0` |

Từ android/, với JDK/SDK/Gradle cache theo README:

```sh
./gradlew --no-daemon clean assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug
```

Khởi động hai session/native server theo [runbook](../../android/docs/review-export-testing.md), cài cả APK lên AVD riêng, chạy đúng class list trong receipt. Sau đó chạy `android/tools/verify_process_death.py --adb <adb> --serial <own-serial> --avd <own-avd> --expected-api 36 --runtime <native-runtime> --evidence <private-json>`. Không skip/fallback khi fixture/provider thiếu. Raw command arrays và source sạch trước chạy được giữ trong packet.

## Bàn giao, cleanup và phần còn lại

Private packet `android100-core-api36-20261222.zip`, 13773052bytes, SHA-256 `ede7d557b8564e17131f165b340025239c065cf8a6b82201be1d92f40452ffa4`; manifest SHA-256 `dedb194aa0a2d8436a39807a42c3a9d0a3879089d04a0dc71c497f1f529d1c7f`. Đã kiểm tra ZIP CRC, exact entries và toàn bộ 174 entry size/hash. Raw packet cần reviewer đọc độc lập, **chưa coi là reviewer đã nhận/kiểm**. Packet gồm APK/XML/logs/commands/diagnostics/receipt/UI artifacts; không commit hoặc public-upload runtime/DB/models/cookies/userdata/full logcat. `cache/issue122` trong UI tar chỉ là tên helper cũ trên AVD task mới, không phải packet #122 lịch sử.

Đã xác minh firewall trở về chain disabled/package allow đúng baseline; MediaStore không còn ảnh test, Downloads rỗng; bảy settings được restore và đọc lại hai lần. Đã dừng đúng emulator và hai backend task sở hữu; workspace cũ giữ nguyên.

PR final-head CI được ghi trên PR và issue bằng URL thật; CI không thay local25native/P01. Chưa chạy lại toàn bộ backend/pipeline local; Product CI kiểm tra riêng theo workflow. Chưa nghiệm thu API24, thiết bị thật, unsigned release, signing, TalkBack/human QA, OCR accuracy/candidate, HTTPS production hay full UI Google/Paddle. Không gọi Google/Paddle thật. #291 và các feature packet mới giữ acceptance độc lập.

Cần Tuấn review helper/receipt/raw packet và xác nhận aggregate scope; sau tích hợp/CI phù hợp, cần Leader xác nhận #100. Giữ #100 OPEN, không tự approve/merge/đóng. Rollback chỉ revert test helper và report, không migration hoặc thay production/schema/model.
