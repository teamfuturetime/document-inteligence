# Review/export client — Issue #99

Owner `tuanqtb123-creator`, Codex hỗ trợ; reviewer dự kiến `congtri2103`.
Backend domain/OpenAPI là nguồn chuẩn; không đổi schema/auth/defaults.

Các SHA, dependency và kết quả trong phần phát triển #99 dưới đây là lịch sử.
Hành vi JSON v2 hiện hành được bổ sung trong mục [#225](#json-v2-và-documentsui-225).

## Development provenance và gates

Base development: PR107 `c5adaf8fe269f4da9bef8abab6f0ef52a0ecd96d`, kế thừa
PR105 `d28d6a3` và PR106 `89fd779`. Main lúc bắt đầu: `f2a9201`.
Các dependencies chưa merge; PR107 đang REQUEST_CHANGES vì R107-01 ở input timeout.
Không sửa upload của Trí hoặc dùng Draft108 làm production baseline. Mọi native proof
của99 phải ghi rõ source/runtime và không thay acceptance của98/100.

## Contract matrix

| Intent | Existing contract | Authority / recovery |
|---|---|---|
| Load/reload | GET `/api/v1/documents/{id}` | Latest run/review from server; compare against bound document/input/run |
| Save changed decisions | PUT `/api/v1/documents/{id}/review` | `run_id`, `expected_revision`, `expected_status`, changed `fields` only |
| Delete | `{is_reviewed:true,reviewed_value:null}` | Explicit decision; never fallback to prediction |
| Restore machine | `{is_reviewed:false,reviewed_value:null}` | Different from deletion or omitted field |
| CAS conflict | HTTP409 | Read latest, show original/local/latest; no automatic write/rebase |
| Confirm | POST `/api/v1/documents/{id}/confirm` | `run_id` + `expected_revision`, persisted valid clean revision only |
| Persisted export | GET `/api/v1/documents/{id}/export?run_id=...&revision=...` | Confirmed exact identity, server bytes; never serialize UI draft as export |

Save omission retains the persisted decision. Missing property, absent review,
unreviewed field, empty string, integer0 and explicit-null are distinct.
Server `review.effective_data`/validation are authoritative; an empty reviewed string
can have null effective data after backend normalization. Save and confirm are separate.
Confirmed reopening requires an explicit user action and `expected_status=confirmed`.

## State and ownership design

Machine prediction, persisted decisions/effective values, unsaved edits, original
comparison base and latest conflict snapshot are separate. One pending mutation at a time;
editing during mutation is disabled initially. Failed/unknown writes retain local edits
and require read-only comparison before another explicit write. A different run cannot
receive the old run's edits. Conflict choice never sends a write itself.

Bind gateway/client lease to backend/owner/session generation plus document/run/input hash.
Verify before/after network and export output; epoch guards discard late UI callbacks.
Background hides access and cancels work; foreground revalidates without replaying writes.
Rotation retains the ViewModel. Process death intentionally loses unsaved in-memory drafts;
no credentials/full review payload in SavedState/disk recovery. User-created export files
are intentional copies outside the app session and are not silently deleted at logout.

## Delivery slices

Contract → typed snapshot/decision models → strict wire mapping → bounded authenticated
transport → read gateway → guarded editor state → edit/null/discard → save/reload → manual
409 comparison → persisted confirm → exact-byte export → scoped document output → Compose
editor/conflict UI → app/session integration → JVM/native/emulator regression → handoff.
Keep buildable milestones and useful commits; dependency commits are not99contributions.
No automatic writes on composition/rotation/resume, no cloud/share without user action,
no broad-storage permissions or backend contract changes.

## JSON v2 và DocumentsUI (#225)

Nút **Lưu JSON từ backend** dùng chung cho v1 và v2 hiện hành. Chỉ mở khi session
đã xác minh, snapshot confirmed/hợp lệ, không dirty/busy/comparison hoặc chooser
đang chờ. Schema và đủ header/items được kiểm theo [contract v2](invoice-v2.md#json-export-v2-225),
không lấy local draft hoặc dựng JSON mới. Legacy save/confirm builders vẫn từ chối v2;
các thao tác đó chỉ dùng giao thức đủ bảng của #224.

Mỗi thao tác có UUID process-local và ticket chứa binding/snapshot. Launcher key
gắn UUID, kết quả cũ/trùng bị loại trước pause, refresh, GET hoặc mở destination.
Recreation trong cùng context giữ ticket đã launch mà không mở chooser lần nữa.
Đổi owner/backend/document/run hoặc mất session xóa ticket nhạy cảm; chỉ giữ ID
opaque của chooser cũ để loại callback. Không serialize URI, draft, cookie, payload
hoặc pending intent xuống disk/SavedState. Process mới không tự khôi phục thao tác.

Callback hợp lệ chỉ giữ URI pending. Chỉ sau RESUMED và GET/session revalidation
cùng context mới tải export. Gateway đối chiếu toàn snapshot trước/sau download;
ViewModel kiểm lại server sau ghi trước khi hiện revision/size/SHA256. 409 chuyển
sang GET comparison, chờ quyết định thủ công; không tự replay export hay thao tác ghi.
Một lần chọn xuất mới xóa feedback cũ để hủy chooser không bị hiểu là lưu thành công.

ContentResolver ghi nguyên response bytes vào content URI người dùng chọn, theo
CancellationSignal và epoch/session checks, đóng descriptor/stream, xóa buffer RAM
khi hoàn tất hoặc lỗi. Không thêm storage permission hoặc network loader khác.
Đăng xuất không xóa bản sao người dùng đã lưu.

SAF và SQLite không có transaction chung: provider có thể đã tạo/truncate đích
trước khi I/O lỗi, hoặc revision thay đổi trong lúc ghi. Khi đó không báo thành
công cho snapshot hiện hành; không tự xóa URI của người dùng hay thử ghi lại để
che lỗi. Receipt/event server ghi nhận tạo artifact, không chứng minh file đã tới
người dùng; lỗi sau GET export có thể đã có một event server nhưng không có client
success. Hủy chooser trước download không gọi export và không tạo event đó.
