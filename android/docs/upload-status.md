# Upload/status #98 — integration contract

Owner congtri2103, Codex hỗ trợ; reviewer **Tuấn — tuanqtb123-creator**.
Nhánh `feat/98-android-upload-status` kế thừa #96/PR#106 và #97/PR#105.
Hai dependency chưa merge main phải được ghi rõ trên PR; source/authorship của Tuấn giữ nguyên.
Backend domain/OpenAPI là nguồn chuẩn; không đổi schema/auth/provider/defaults.

## Các mốc triển khai và kiểm chứng

1. Tích hợp session/picker → merge dependency, build/lint/JVM/instrumented compilation.
2. Session lease chứa owner/generation → host/native tests chống stale401/đổi account.
3. URI snapshot revalidation → content/MIME/actual cap/digest/permission tests.
4. Product JSON mapping → contract tests cho document/run/result/error, giữ prediction/review riêng.
5. Raw upload transport → fixed length, query encoding, cap, cancel/no redirect/no auto retry.
6. Readiness/capability gates và idempotency operation → key ổn định khi manual retry cùng owner/input.
7. Bounded poll/ViewModel → queued/running/terminal, timeout/cancel/rotation/late results.
8. UI picker→upload/status → owner change clears input/result; không tự replay login/upload.
9. Native Tesseract integration → synthetic content URI→raw202→poll→model result; provider thật.
10. Evidence/runbook/PR → đúng source SHA, checks thật và reviewer; #100 nghiệm thu riêng.

## Input và ownership

#98 dùng `SelectedImage(uri,mimeType,displayName?,sizeBytes,sha256)` của #97.
Mỗi upload/manual retry tự reopen/close ContentResolver stream, kiểm permission/MIME/signature,
actual5MiB và digest của snapshot; nội dung đổi yêu cầu chọn lại. Không upload bitmap preview,
chuyển URI thành filesystem path hoặc persist grants/encoded bytes để background upload.

Một operation gắn owner + session generation + input digest + document_type/data_origin + UUID key.
Chỉ retry tường minh cùng operation trong cùng session; khác owner/input/config không tái sử dụng.
Trước gửi và sau nhận phải kiểm lease. Nếu kết quả write chưa rõ, giữ key cho retry cùng operation;
không tự retry POST hoặc suy accepted202 là OCR thành công.

Readiness/capabilities được đọc trước upload; backend admission vẫn có thẩm quyền. Poll chỉ GET,
bounded/deadline/cancel, verify document/run/hash/type/origin trước publish. Session đổi/xóa input
vô hiệu state/result cũ. Config recreation giữ ViewModel; process restart bắt đầu trống.

## Phạm vi

Raw PNG/JPEG theo OpenAPI với `document_type`, `data_origin`, optional filename và Idempotency-Key.
UI chọn synthetic/sample tường minh, trạng thái và kết quả máy; review/null/CAS/export UI thuộc #99.
Native #100 sau các lát cắt tích hợp; không camera/PDF/background upload/public deployment.
Không nhận controlled-provider/mock kết quả là native OCR evidence.
