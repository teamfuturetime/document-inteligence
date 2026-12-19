# Android persisted document library — 18/12/2026

Issue [#182](https://github.com/teamfuturetime/document-inteligence/issues/182),
PR [#194](https://github.com/teamfuturetime/document-inteligence/pull/194).
Trí/congtri2103 triển khai với Codex hỗ trợ; reviewer độc lập dự kiến Tuấn/tuanqtb123-creator.
Base main `eb5e4ea`; code/test tree kiểm cuối `532d42790167ec43f662bbadfd21a0f3cafe0157`.
Commit handoff tiếp theo chỉ tài liệu; lần native cuối có test mới chưa commit, bytes trùng
commit532d427 sau đó, không gọi đó là execution trên checkout sạch.

## Thay đổi và nguồn chuẩn

List/summary/page DTO, strict JSON reader dùng chung ProductJson, GET-only gateway ngoài main,
owner-scoped list/detail ViewModel, navigation locks và Compose list/detail được nối vào AppShell.
Mở lại persisted latest review, phân biệt pending/failed/unavailable; GET không tạo document/run/
revision/event. Giữ session/CSRF/CAS/null/zero/no-replay, backend production/schema/permissions/
Gradle pins. Backend chỉ thêm fixture/tests synthetic; không kế thừa #185 để tạo dependency giả.

[Flow, interfaces, lifecycle và cách chạy](../../android/docs/document-library.md).
Danh sách và detail chỉ RAM. Gate render trước effects; khác owner/backend không thấy dữ liệu cũ.
Cùng owner STOP/recreate giữ target trong RAM cho ReviewWorkspace giữ draft/export ticket, ẩn UI
cho tới verified/resumed. Mở detail khóa form và recheck navigation guard sau ACK. Dirty/busy/
conflict/export/upload pending được giải thích, không tự bỏ draft hoặc gửi write.

## Validation

- macOS13.5ARM64, Oracle JDK21.0.1, Gradle8.13/AGP8.13.2, SDK36/BuildTools35.0.0, AOSP
  API36arm64/emulator36.1.9 dùng AVD riêng của lượt làm việc. Python3.14.5 environment backend
  có sẵn, PYTHONPATH trỏ checkout; không nhận fresh locked install local.
- Debug APK/instrumented APK, lintDebug và full JVM: **100PASS**, 0failure/error/skip;
  riêng documents **22PASS**. Các tests cũ của review/upload/session vẫn trong full JVM.
- Native documents package: **10PASS**, 0failures.2strict object-reader +2library wire +2controlled
  Compose +2real Android TCP/auth/SQLite proofs +2real app UI proofs. Không cộng các lượt subset
  trước đó thành unique totals. Shell regression4tests cũng đã PASS ở lượt riêng trước final
  status panel; không gọi là fresh full-native rerun.
- App UI proof: page1mười rows→page2một row→persisted confirmed revision3/amount0, không upload;
  edit25 không Save→Activity recreation giữ draft/revision3; nút mở row bị khóa. Owner alpha→beta
  xóa selected/review alpha, chỉ còn một beta row; queued document không có confirm/review form.
  Stats document/run/revision/event/write không đổi trong các lượt GET/UI này.
- Backend/pipeline **730PASS** ngoài sandbox, 0failures. Ruff check/format142files PASS;
  contracts generator check29PASS; repository và whitespace checks PASS.
- Native backend auth/SQLite thật nhưng PNG/prediction/confirmed review được **seed controlled**,
  confidence unknown/`ocr_executed=false`. Không native OCR hoặc accuracy benchmark, không dùng
  fixture làm quality/candidate proof. API24/real-device/TalkBack/whole upload-export native
  regression chưa chạy trong issue này.
- CI đúng head cuối đang chờ tại thời điểm commit report. Kết quả live và reviewer request
  cập nhật trên PR194; local PASS không là independent review hoặc quyền merge.

## Failed attempts và pending

Fixture đầu dùng string cho strict ProductRun.created_at, hai fixture tests fail ở startup.
Đã commit nhầm fixture trước xác minh, giữ nguyên lịch sử: `ce02603` rồi correction `7ac9537`
chuyển sang timezone-aware datetime. Giữ assertion, sau sửa2/2fixture tests và full730PASS.
Failed runtime chưa phục vụ native proof; runtime mới được dùng cho các native tests sau sửa.
Không amend/reset, nới schema hoặc dùng failed attempt như PASS.

Raw logs, APK/AVD và disposable DB giữ ngoàiGit. Native proof là phạm vi trên, không thay #100/
#121/#175/#176/#177 hoặc acceptance OCR. Filters #183, history #184 và reprocess #186 đi PR riêng;
Tuấn giữ UI tasks #187–#191. Chưa approve/merge hoặc đóng issue thay reviewer/Leader.

## Correction sau independent review R194-01 — 19/12/2026

Tuấn request changes tại head302f1db: LibraryOwner constructor ném khi settings.baseUrl rỗng,
trước verified gate ở cả lifecycle và AppShell. Sửa key chưa cấu hình thành trạng thái unbound;
không cho bind/read/retain/render dữ liệu ở key đó. Endpoint validation/auth không thay đổi.
Fresh debug/instrumented build, lint và102JVM PASS; native tổng hợp17PASS (10library +4shell
+2actual-debug UI reproductions +1controlled release-default composition). Có ca clear backend
sau mở confirmed revision3; review/page/document bị clear, configuration error vẫn hiện, Activity
recreate không crash. Release defaults chỉ kiểm trong JVM/debug Compose host, chưa release APK.
Giữ nguyên20commit đã push, correction là commit mới, chờ CI head mới và Tuấn review lại; không rewrite.
