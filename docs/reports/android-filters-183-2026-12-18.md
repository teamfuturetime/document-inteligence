# Android server filters — 18/12/2026

Issue [#183](https://github.com/teamfuturetime/document-inteligence/issues/183),
PR [#197](https://github.com/teamfuturetime/document-inteligence/pull/197).
Trí/congtri2103 triển khai với Codex; reviewer độc lập Tuấn/tuanqtb123-creator chưa review.
Stacked base `302f1db413482daf765a8f29f16147d3f2e1479f` của #182/PR194; không cộng lại commits cha.
Code/test tree kiểm cuối `6a59e7a46a0e0502fe2f37e267bb5a059f76ef41`; handoff tiếp theo chỉ docs
và KDoc, không đổi bytecode/hành vi. Không merge hoặc đóng issue.

## Kết quả

[Flow/runbook/giới hạn](../../android/docs/document-filters.md). Filters đi GET toàn backend,
không lọc trang cục bộ. Query generations, server-total validation, resetoffset0, manual refresh,
bounded correction, empty/error/clear UI và lifecycle isolation được nối vào thư viện #182.
Chọn query khác vẫn giữ selected review/draft và navigation guards. Không thay production
backend/schema/session/CSRF/permissions/toolchain; fixture controls nằm riêng backend/tests.

## Validation

- macOS13.5ARM64, Oracle JDK21.0.1, Gradle8.13/AGP8.13.2, SDK36/BuildTools35.0.0,
  AOSP API36arm64/emulator36.1.9, AVD riêng của lượt làm việc. Python3.14.5 environment có sẵn,
  PYTHONPATH trỏ checkout; local không phải fresh locked install.
- Full JVM **115PASS**, documents **37PASS**,0failures/errors/skips. Debug APK, instrumented
  APK và lintDebug PASS. JVM có filtered bounded repair/repeated shrink, old page/error,
  owner/backend gate, transport401 và query/row contract regression.
- Native documents package **24PASS**,40.618s:10ca kế thừa #182,2filter controls,2filtered panel,
  2filtered Android JSON,2Android TCP/query proofs và6actual-app UI proofs. Không cộng subset
  runs thành unique totals. Lượt tổng hợp chạy trên code/test tree sạch trước handoff docs.
- TCP/global proof: succeeded duy nhất nằm ngoài unfiltered page1 vẫn trả về ở offset0;
  combined application+succeeded rỗng; đủ5status và2type totals khớp backend SQLite.
- UI proof: page2→filter reset0→combined empty→clear; dirty amount25/revision3 giữ khi lọc và
  open-other bị khóa; controlled503 giữ owner/query, một GET khi manual retry; old queued
  response bị giữ trong lúc succeeded query hoàn tất; refresh offset10→0 bằng đúng2GET;
  refresh giữ active filters; recreation giữ query, alpha→beta/logout bỏ query/data.
- Backend/pipeline **733PASS**,102.50s ngoài sandbox. Fixture mới3PASS, Ruff check/format144files,
  contracts check29, repository check, manifest6/product150samples, evaluator contract6fixtures
  và whitespace PASS. Evaluator này chỉ kiểm contract fixtures, không là OCR benchmark.
- Android TCP/auth/SQLite thật; PNG/predictions/review/status được seed controlled,
  confidence unknown, `ocr_executed=false`. Fault503/hold là injection; shrink chuyển mười
  synthetic rows giữa seeded owners rồi restore. Stats document/run/revision/event/write
  không tăng khi app lọc/refresh/mở/đóng. Không claim OCR/physical network outage/API24/
  real-device/TalkBack/full upload-export native acceptance.
- CI Product/Android trên exact final head chờ lúc commit report; cập nhật live ở PR197.
  Parent PR194 phải được review/tích hợp trước; chưa có independent approval hoặc quyền merge.

## Failed attempts

Lint phát hiện `library_filter_empty` chưa dùng sau commit controls/integration; commit65e5f31
nối nó vào filtered-empty UI, full lint cuối xanh, không thêm baseline/suppression. Hai lần UI
probe đầu chỉ cuộn ancestor ngang nên chip còn ngoài viewport dọc; helper cuộn cả hàng chip
vào viewport trước rồi bấm. Giữ nguyên assertions server query/total; test physical click
cuối và full24PASS. Không tính failed attempts là PASS, không rewrite history.

Raw logs/APK/AVD/runtime ngoàiGit. #184/#186 đi nhánh riêng từ #182, Tuấn giữ #187–#191.

## Đồng bộ dependency sau review R194-01 — 19/12/2026

Nhận parent correction0a4170e bằng merge giữ nguyên20feature commits, không rebase/cherry-pick
lặp công việc cha. Blank LibraryOwner là unconfigured key, không bind/read/retain/render data.
Fresh debug/instrumented build, lint và117JVM PASS;31native PASS (24documents cũ +3empty-backend/
release-default regressions +4shell). Release defaults chỉ debug host, không release APK. Fixture
filters riêng loopback18183, synthetic/noOCR; backend/pipeline733 ở trên là lượt trước, không rerun
backend cho thay đổi Kotlin/docs này. Integration commit/head CI mới cập nhật trên PR197.
