# Android read-only document history — 18/12/2026

Issue [#184](https://github.com/teamfuturetime/document-inteligence/issues/184),
PR [#199](https://github.com/teamfuturetime/document-inteligence/pull/199).
Trí/congtri2103 với Codex hỗ trợ; reviewer độc lập Tuấn/tuanqtb123-creator chưa review.
Stacked base `302f1db413482daf765a8f29f16147d3f2e1479f` của #182/PR194, không cộng commits cha.
Code/test tree kiểm cuối `599d533008dd2a26cc44b983638f845c050e56f3`; handoff sau đó chỉ docs.
Chưa approve/merge hoặc đóng issue.

## Kết quả và giới hạn

[Flow/runbook](../../android/docs/document-history.md): canonical target, typed metadata,
strict bounded shared reader, GET-only current lease, bounded off-main fetch/parse và byte wipe,
owner/backend/document generation, synchronous verified/RESUMED rendering gate, manual panel
open/close/refresh và incremental local rendering. Không đổi backend production/schema/session/
CSRF/permissions/toolchain, không sửa run cũ, rollback hoặc tác động ReviewViewModel.

Latest marker lấy ID từ detail hiện đang mở; history không có latest ID riêng nên không suy từ
ordering hoặc gọi history refresh là đã cập nhật detail. Timestamp giữ explicit timezone. Unknown
action dùng nhãn local cố định kể cả chuỗi dài trong budget JSON; không lưu raw action/changes,
prediction fields/spans/provider metadata trong DTO/UI/log. History200runs/1000events/2MiB vượt
limit thì error, không hiển thị một tập con rồi gọi là đầy đủ. Chỉ RAM, không persist cache.

## Validation

- macOS13.5ARM64, Oracle JDK21.0.1, Gradle8.13/AGP8.13.2, SDK36/BuildTools35.0.0,
  AOSP API36arm64/emulator36.1.9, AVD riêng của lượt làm việc. Python3.14.5 environment có sẵn,
  PYTHONPATH checkout; local không phải fresh locked install.
- Debug/instrumented APK, lintDebug, **123JVM PASS** (23history),0fail/error/skip.
- Fresh native tổng hợp **25PASS**,39.993s:11history (2controlled Compose,2Android wire,
  2Android TCP/backend comparison và5actual-app UI),10library và4shell regression. Không cộng
  subset runs thành unique totals; lượt tổng hợp trên code/test tree19 trước docs handoff.
- Real Android TCP/auth/SQLite so toàn bộ run/event IDs, revision và timestamps với GET backend;
  old run đứng đầu nhưng latest marker vẫn theo detail. Stale lease bị từ chối, beta đọc alpha404.
- Actual app giữ dirty amount25/revision3 qua open/refresh/close; không tăng document/run/revision/
  event/write stats. Held history A không sang B; owner switch xóa panel/result cũ. Controlled503
  không logout hoặc auto retry; manual retry một GET. Controlled empty có nhãn rõ, refresh trả
  history persisted. Recreation GET lại nếu panel mở, panel đóng không có history GET.
- Backend/pipeline **734PASS**,93.42s ngoài sandbox.4history fixture tests PASS; Ruff check/
  format146files, contracts29, repository check, manifest6/product150samples/evaluator6contract
  fixtures và whitespace PASS. Evaluator contract không phải OCR quality benchmark.
- Machine predictions/review/save-confirm-export events đều **seed controlled**, confidence unknown,
  `ocr_executed=false`, không worker/OCR. Native backend là auth/SQLite thật nhưng không chứng minh
  OCR hoặc write/export workflow.503/hold/empty là explicit test injections, không physical outage.
  API24/real-device/TalkBack/full upload-export native regression chưa chạy trong issue này.
- Exact-head Product/Android CI đang chờ lúc commit report; cập nhật run URLs thật tại PR199.
  Parent194 và independent review vẫn cần trước tích hợp; local PASS không là approval.

## Failed attempts và corrections

Commit event `f372a56` vào trước dependency HistoryRun/HistoryTime do chạy tiếp trong lúc Gradle
đang build; checkout trung gian thiếu dependency. Giữ lịch sử, bổ sung ngay `2d56fc0` và JVM xanh;
không dùng intermediate commit làm validation source, không rewrite. Sau đó đợi hoàn tất từng mốc.
Ruff bắt line length của SQL fixture trước commit, đã sửa; fixture2+fault2/full734 cuối xanh.
Mốc cuối bỏ giới hạn action256 do client tự thêm: contract không có giới hạn đó và yêu cầu unknown
action fallback; regression chuyển unknown1024ký tự sang OTHER, vẫn giữ2MiB/parser budgets.

Raw logs/APK/AVD/runtime ngoàiGit. #183 và #186 là sibling PRs từ #182; Tuấn giữ UI #187–#191.

## Đồng bộ dependency sau review R194-01 — 19/12/2026

Nhận parent0a4170e bằng merge giữ20feature commits; resolve doc EOF giữ cả link history lẫn
correction note của library. History bind/render/lifecycle cũng từ chối owner chưa cấu hình;
regression kiểm clear metadata và không GET dưới blank owner, kể cả trước effect. Fresh debug/
instrumented build, lint,126JVM và28native PASS (11history/13library/4shell),44.083s native.
Library có3empty-backend/release-default regressions mới; release defaults chỉ debug host.
Fixture history riêng loopback18184/noOCR. Backend734 ở trên là lượt trước, không rerun cho
Kotlin/docs sync; CI integration head mới và independent review cập nhật ở PR199.

## Đồng bộ main và đổi base PR199 — 19/12/2026

Merge main70a89b2e4fab77126a3ec36c5e28dcccb1b344bf từ head45d1adc; PR199 chuyển base sang main sau khi library194/source192 đã tích hợp. Không conflict; giữ theme control và history panel ở AppShell, không đổi logic history. Giữ20feature commits và các integration merges, không rewrite/squash.

Fresh build debug/instrumented APK/lint PASS;176/176JVM,40/40nativeAPI36arm64 (11history/13library/9source/4shell/3theme-control),8/8focused backend history/fault/library/source PASS. Contracts29/repository188Markdown/Ruff check và format150files/diff PASS. Native HTTP/auth/SQLite dùng fixture synthetic seed/noOCR;503/hold/empty controlled, release-default composition là debug host. Không claim releaseAPK/API24/real-device/TalkBack/full viewer/OCR. Full734backend ở trên là lịch sử, không phải fresh full-suite local.

CI exact-head mới và review Tuấn cập nhật trên PR199; issue184 còn mở. Lượt này chỉ đồng bộ main/dependency và evidence, không gộp filters/reprocess sibling hoặc tự approve/merge.
