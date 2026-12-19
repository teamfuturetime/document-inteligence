# Android source image/evidence data — 18/12/2026

Issue [#185](https://github.com/teamfuturetime/document-inteligence/issues/185),
PR [#192](https://github.com/teamfuturetime/document-inteligence/pull/192).
Trí/congtri2103 triển khai với Codex hỗ trợ; independent reviewer Tuấn/tuanqtb123-creator.
Chưa có independent approval hoặc quyền merge/nghiệm thu thay reviewer.

## Phạm vi và source

Base main `4134b34586077056de7ab4e29f74b0bfa5cb905e`; production/test source kiểm cuối
`aff7c5b`. Commit handoff sau đó chỉ README/docs/report, không thay code đã chạy. Khi kiểm
cuối, tài liệu bàn giao đang được chuẩn bị trong working tree; không gọi đây là checkout
Git sạch hoặc integrated-main acceptance. Không port nhánh cá nhân cũ.

Có source identity/frame/box và immutable spans/field references, authenticated PNG GET,
RAM decoder, bounded source workers/cancel cleanup, coroutine gateway, SourceViewModel và
`rememberSourceState` làm seam cho #188/#189. Giữ backend production/API/schema/permissions/
Gradle pins và predictor/review semantics. Backend chỉ thêm test fixture và tests cho fixture.
Viewer/zoom/pan/overlay UI chưa triển khai, thuộc Tuấn; source seam chưa tự gọi trong AppShell.

[Integration contract, budgets, lifecycle/ownership và lệnh chạy](../../android/docs/source-evidence.md).
Hard cap64MiB, thực tế `min(64MiB, maxHeap/16)`; frame16Mpixel, preview edge2048, deadline15s,
tối đa2workers kể cả cleanup. Client policy có thể từ chối ảnh trên thiết bị heap thấp;
không hứa mọi ảnh hợp lệ backend đều vừa RAM mọi thiết bị hoặc native decode dừng tức thì.

## Kết quả local

- macOS13.5/ARM64; Oracle JDK21.0.1, Gradle8.13/AGP8.13.2 theo repo, SDK36/BuildTools35.0.0.
  Dùng SDK/cache có sẵn, không đổi pins hoặc JDK mặc định toàn hệ thống.
- `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, `:app:lintDebug`: PASS.
- Full `:app:testDebugUnitTest`: **118 PASS**, 0failure/error/skip; riêng source **40 PASS**.
  Gồm host JVM TCP controls; không gọi chúng là Android TCP.
- Source package instrumented trên AOSP API36/arm64-v8a, emulator36.1.9, AVD mới riêng:
  **7 PASS**, 0failures. Ba decoder controls, hai Android JsonReader wire controls và hai
  native Android→FastAPI/session/SQLite source proofs được phân biệt theo tên test.
- Native proof kiểm ảnh đỏ/xanh của hai owner synthetic: PNG digest bằng `input_sha256`,
  frame120x80, pixel đúng, stale lease không dùng được và foreign image404. Fixture seed
  queued runs/PNG rõ ràng, **không chạy OCR**; không gọi đây là full upload/OCR/picker hoặc
  nghiệm thu API24/real-device. Không sửa policy auth, CSRF, TLS hoặc dùng dữ liệu thật.
- Backend/pipeline ngoài sandbox: **710 PASS**, 0failures. Hai source-fixture tests nằm trong tổng này; không cộng lại kết quả focused.
- Ruff check/format trên backend/scripts/pipeline: PASS139files; contracts generator
  `--check`: PASS29; repository checker và diff whitespace: PASS.
- Python kiểm backend dùng environment hiện có Python3.14.5 với `PYTHONPATH` trỏ source
  checkout; không nhận là fresh locked install. Remote locked Product CI đúng head cuối
  vẫn là gate, kết quả live ở PR192; tại commit report này chưa ghi CI cuối đã hoàn tất.

Các lệnh Android chạy từ `android/` với JDK/SDK/Gradle cache riêng. Backend/pipeline chạy
`python -m pytest backend/tests pipeline/tests -q`; các lệnh Ruff/contracts/repository theo
AGENTS. Command đầy đủ và fixture launch/instrumentation ở runbook được liên kết phía trên.

## Failed attempts và giới hạn

- Emulator37.3.10 không boot trên host do `HV_DENIED`; không có test execution từ lượt đó.
  Chuyển sang binary36.1.9 đã có, không hạ SDK/minSdk hoặc sửa checks.
- Decoder control ban đầu2PASS/1FAIL vì boundary PNG ném ImageSelectionException thay vì
  IOException của source API. Đã translate exception trong decoder, giữ nguyên assertion;
  sau đó3/3PASS và nằm trong final7/7.
- Lượt native proof đầu có JUnit runner error do chữ ký coroutine test không trả Unit.
  Sửa test method return type, không đổi production/assertions; giữ log failed attempt.
- Full backend trong sandbox:701PASS/9FAIL, cùng lỗi socket bind localhost bị sandbox
  chặn ở worker-lifecycle child. Không skip/nới test; chạy lại ngoài sandbox có kết quả
  ghi ở mục trên. Đây không phải9bug production được sửa trong PR này.
- Source ViewModel/lifecycle privacy gates có JVM coverage; UI consumer/gesture/TalkBack,
  API24 và whole-app native regression không được nhận là đã kiểm từ source7tests.
- Không chạy native OCR, benchmark, candidate/holdout hoặc quality acceptance. Các packets
  #100/#121/#175/#176/#177 giữ kết luận/gates riêng.

Raw logs, failing attempts, local APK/AVD/runtime và fixture DB giữ ngoàiGit. Không đăng cookie,
bytes response hoặc raw stderr nhạy cảm lên GitHub. PR phải có Product/Android checks đúng
head, Tuấn review độc lập; không self-approve/merge, đóng issue hoặc coi build là nghiệm thu.

## Correction sau independent review R192-01 — 19/12/2026

Tuấn request changes tại head0e89916: SourceContext bị dựng trước verified gate khi backend
rỗng và document còn giữ. Thêm factory nullable gate verified/backend trước strict constructor,
không map document khi chưa xác minh; effect clear binding và đóng ảnh RAM đã giữ. SourceContext
vẫn từ chối blank khi gọi trực tiếp, không nới endpoint/auth hoặc tạo fallback network.
Fresh debug/instrumented build, lint,120JVM PASS;9native source PASS (7ca decoder/wire/TCP cũ
+2actual Compose seam regressions). Retained image bị close, không thêm fetch; empty release
configuration được kiểm trong debug test host. Chưa full viewer/release APK/API24 hoặc OCR proof.
Giữ20commit ban đầu, correction là commit mới, chờ CI head mới và Tuấn review lại; không rewrite.
