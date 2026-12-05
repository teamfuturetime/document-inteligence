# Android upload/status #98 — native verification 05/12/2026

congtri2103 với Codex hỗ trợ. Source `107fa3bb80453017dea602b1f6d1f339244aafa9` sạch khi chạy;
kế thừa #96/PR#106 và #97/PR#105 qua dependency merge `0f2ceaf`, giữ commits/authorship gốc.
[Receipt/source hashes](../evidence/android-upload-native-2026-12-05.json),
[runbook và handoff](../../android/docs/upload-status.md). Reviewer: **Tuấn — tuanqtb123-creator**.

## Hành vi và giới hạn

ContentResolver reopen/close mỗi upload/retry, MIME/signature/actual5MiB/digest matching.
Session lease kiểm issuer/backend/owner/generation trước gửi, mỗi chunk và sau response.
Readiness/capability/media/size gate trước POST; raw bytes/query encoded/Idempotency-Key;
bounded response2MiB, no redirect/application auto-retry. Operation giữ key cho manual retry;
đã biết document thì retry GET poll. Poll timeout/cancel/rotation/late-result guards giữ identity.

UI chọn type/data_origin, accepted khác OCR complete; machine result tách persisted review và null/0.
Owner/input/config đổi xóa operation/input/result; readonly resume validation không đổi binding.
Background hủy theo dõi; server có thể vẫn xử lý. Process restart trống, không background replay.
Không review/confirm/export UI, camera/PDF, model tuning hoặc backend runtime/schema/default changes.

## Kết quả cuối

| Check | Kết quả |
| --- | --- |
| Debug build/lint và unsigned release build/lint | PASS |
| JVM | 36 PASS, 0 failures/errors/skips |
| Full instrumented AOSP API36 ARM64 | 61 PASS, 0 failures/errors/skips |
| Full backend/pipeline | 552 PASS, 0 failures/skips |
| Ruff/format, contracts, repository | PASS129 files, 29 contracts, 130 Markdown/config/YAML |

61 instrumented gồm session/shell22, picker20, selection binding1, input2, product JSON2,
raw HTTP/admission3, scheduler/poll/retry4, real upload/Tesseract/owner3, panel3, real upload UI1.
Source-hash receipt chứa tên từng case để đối chiếu, không nhận compile androidTest là execution.

Native real upload: development PNG qua test-only ContentProvider→selected snapshot→raw202→worker
Tesseract5.5.2/pinned tessdata→bounded poll succeeded; verify SHA/type/origin/run, engine metadata
và năm machine fields. Cùng operation/key gọi lại giữ document/run và chỉ tăng document count1.
Changed digest/owner lease và unready backend bị chặn. UI login→select URI→upload→recreate→result
chỉ tăng document count1; logout xóa selected input/result. Đây là native workflow, không OCR quality.

## Correction history

Lượt đầu dùng `hoa_don_000` do chưa kiểm split trước copy; manifest thực tế là test, trong khi
asset README đã ghi nhầm development. Đã nhận lỗi, đổi sang verified development `hoa_don_007`,
thêm provenance/hash guard và giữ commit/log cũ. Không đọc annotation, tính accuracy, chọn candidate
hoặc thay inference/rules theo lượt đầu; không nhận nó là independent holdout measurement.
Lượt regression cuối dùng runtime sạch và active development asset; không xóa/ghi đè evidence cũ.

Test harness ban đầu suy luận Kotlin runBlocking return type từ assertThrows làm JUnit báo
method should be void; đã dùng runBlocking<Unit>, targeted/full reruns PASS. Không sửa expected
assertions, suppress lint, skip native tests hoặc giảm CI gates.

## Pending

Dependency PRs/main integration và Tuấn review độc lập; CI đúng pushed head ghi tại PR.
#99 review/export UI của Tuấn và full-UI acceptance #100 vẫn riêng. API24/real device/screen reader,
production HTTPS và quality/candidate acceptance chưa được chứng nhận. Không tự merge/đóng issues.
