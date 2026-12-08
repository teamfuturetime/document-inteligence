# Review/export client — Issue #99

Owner `tuanqtb123-creator`, Codex hỗ trợ; reviewer dự kiến `congtri2103`.
Backend domain/OpenAPI là nguồn chuẩn; không đổi schema/auth/defaults.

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
