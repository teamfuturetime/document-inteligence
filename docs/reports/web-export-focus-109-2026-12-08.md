# Confirm/export focus — #109

Codex hỗ trợ canhtungdz; ngày 08/12/2026 (Asia/Ho_Chi_Minh).
Base main `ae7a6627dbf4318691d04627aa8bf44aafe1b53c`, test fix `0632418`,
browser coverage `966791b`. macOS arm64, Node24.16.0/npm11.13.0, Chromium.

## Diagnostic và thay đổi

Test cũ resolve một Response bên trong act nhưng không await promise đọc body đó;
assertion sau chỉ đợi export enabled. Body parsing, parent/base cập nhật và passive
focus effect là các completion boundaries khác nhau. Nhánh giữ focus có thể kiểm quá
sớm trước một focus-steal trễ. Đây là điểm yếu harness xác định bằng đọc flow; original
Windows intermittency chưa tái hiện trên máy macOS, không khẳng định root cause CI đã chốt.

Test mới giữ riêng JSON body: trước release, confirm/export disabled; release và await
body trong async act để flush operation, parent và effects; sau đó kiểm status confirmed,
export enabled và focus cho cả hai nhánh. Không sửa production hoặc nới assertions/timeouts.

Browser keyboard suite giữ confirm response, di chuyển bằng Tab trước ACK ở nhánh
moveFocus=true. Sau ACK/status settlement, kiểm giữ focus hoặc chuyển sang export;
tiếp tục download để giữ coverage persisted export giả lập hiện có. Đây là HTTP doubles,
không phải native OCR hay bằng chứng backend persistence mới.

## Kết quả thực chạy

| Lệnh / source | Kết quả |
|---|---|
| Focused focuses export after confirm | PASS 2/2 |
| ReviewPanel.test.tsx | PASS 39/39 |
| python3 scripts/dev.py frontend-check, 0632418 | PASS contracts/typecheck/lint/format, 104 tests, build |
| playwright.keyboard.config.ts, 966791b | PASS 4/4: 1280/390px × moveFocus false/true |

Giữ [failure và rerun Windows lịch sử](https://github.com/teamfuturetime/document-inteligence/issues/109).
Local Windows/Linux execution chưa chạy; Product CI trên actual PR head phải cung cấp
cross-platform evidence trước kết luận. Reviewer theo yêu cầu owner: tuanqtb123-creator;
chưa có review độc lập hoặc quyền merge.
