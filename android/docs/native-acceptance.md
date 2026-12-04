# Native acceptance #100

Owner congtri2103, Codex hỗ trợ. Reviewer: **Tuấn — tuanqtb123-creator**.
Branch `test/100-android-native-acceptance` kế thừa #98 và các dependencies #96/#97.
Backend domain/OpenAPI giữ nguyên; chỉ thêm native test harness/runbook/evidence.

## Các mốc

1. Ghi matrix/dependencies → repository checks; #96/#98 native proof đã có.
2. Native API harness → real Android TCP/session/CSRF, bounded bodies/no redirects/replay.
3. URI→native OCR→explicit-null save/reload→409→valid persisted confirm/export → native checks.
4. Foreign-owner read/write/export, logout/revoke và stale state → real backend/SQLite.
5. System picker synthetic và offline/reconnect → AVD riêng; không tác động thiết bị thật.
6. Clean checkout build/regression + evidence/handoff → rõ SHA/toolchain/backend/model hashes.

## Acceptance matrix và pending

| Luồng | Bằng chứng cần có |
| --- | --- |
| Config/login/session/expired/revoked/owner | #96 native tests và #100 regression |
| System picker→raw upload202→native OCR/status | Picker UI và #98 native chain |
| Explicit-null review/save/reload/409 | #100 native API checks; UI phụ thuộc #99 |
| Persisted confirm/export, owner isolation | #100 native API checks; UI phụ thuộc #99 |
| Offline/reconnect và no write replay | AVD network control + native session recovery |
| Checkout sạch/build/pins/results | Source SHA, fresh build output và XML receipts |
| Independent review/Leader integration | Tuấn review, CI đúng head; chưa tự đóng issue |

**Chưa hoàn tất toàn bộ #100:** #99 review/export UI do Tuấn sở hữu và hiện chưa có PR tích hợp.
API tests không thay thao tác chỉnh sửa/xóa/đối chiếu409/confirm/export trên UI thật.
Không implement #99 thay Tuấn hoặc gọi workflow/API pass là quality/candidate acceptance.
Chỉ development synthetic sample; không đọc annotations trong inference hoặc điều chỉnh OCR.
