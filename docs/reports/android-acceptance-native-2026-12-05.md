# Android acceptance #100 — verified portion and pending UI

congtri2103, Codex hỗ trợ. Source `f5a627e` sạch; kế thừa #96/PR#106, #97/PR#105 và #98/PR#107.
[Runbook/matrix](../../android/docs/native-acceptance.md), [receipt/source hashes](../evidence/android-acceptance-native-2026-12-05.json).
Reviewer: **Tuấn — tuanqtb123-creator**. Không tự merge hoặc đóng issue.

[Runtime provenance](../evidence/android-native-runtime-provenance-2026-12-05.json) ghi hashes thật của
backend/pipeline production trees, lock/config source, vie/eng traineddata, Tesseract executable,
debug/unsigned-release APK, Emulator37.3.10 và system image API36 ARM64 revision2. Production trees
match main f2a9201; không thay model/config. Binary inspection xác minh release cleartext=false,
không broad-storage permissions và không test image/provider/control routes/fixture credentials
trong main APK. Không commit model weights, SDK, APK, keystore hoặc backend runtime.

## Kết quả

Từ Git source sạch và app build output được clean, lệnh clean/debug build/lint/JVM/connected
instrumented/release build/lint PASS. **36 JVM +64 native tests, zero failures/errors/skips**.
64 gồm61 ca #96/#97/#98 và3 ca acceptance mới; oracle hai ca late-selection cũ được làm chặt hơn.
Backend/pipeline552 PASS kế thừa #98, backend/pipeline production sources không đổi trong100;
không chạy lại suite đó chỉ để có lượt mới. Contracts29/Ruff/format129 giữ PASS.

| Phần đã xác minh | Evidence |
| --- | --- |
| Native system Photo Picker→URI grant→UI upload→real OCR | Seed development MediaStore PNG, assert SHA256, raw202/poll/result |
| Native API review/null/reload/CAS | reviewed=true/value=null giữ sau reload, prediction không đổi, stale409 không replay |
| Persisted confirm/export | invalid confirm422; valid persisted revision confirmed/exported; đúng document/run/revision |
| Owner isolation | Foreign owner read/write/export404; old lease không dùng sau đổi account |
| Offline/recovery | Kernel package deny rule, verified owner ẩn, restore exact flags, same owner/no new document |
| Late-result oracle | Đợi parent selection launch completion trước assertion và cleanup |

Review values được nhìn từ development fixture sau inference, gửi qua API như chỉnh sửa tường minh;
không đọc annotation hoặc đưa gold vào OCR, không benchmark/quality/candidate claim.
Native API mutation không thay UI editing/export acceptance của #99.

## Môi trường và attempts

macOS arm64, Oracle JDK21.0.1 (CI vẫn pin21.0.10), Gradle8.13/AGP8.13.2, SDK36/BuildTools35,
AOSP API36 ARM64 AVD riêng; backend loopback, auth/SQLite thật và Tesseract5.5.2/pinned model hashes.
Raw logs/XML/SDK/cache/AVD/runtime giữ trong thư mục task ngoài Git, không public secrets/DB/uploads.

Offline harness lần đầu từ chối firewall output chưa biết trước khi đổi rule. Đã đọc output thật
`chain:disabled`/`package:allow`, map tường minh và assert exact restoration; targeted/full PASS.
Không bỏ assertions, suppress lint, skip tests hoặc đổi production network policy để qua test.
Earlier #98 test-split workflow input correction được giữ trong report/asset README của #98;
active acceptance asset là manifest-verified development `hoa_don_007`.

## Phần chờ

**#100 chưa Done:** #99 review/export UI của Tuấn chưa có PR tích hợp tại lúc kiểm. Cần ghép và chạy
UI sửa/xóa explicit-null→save/reload→manual409 compare→confirm/export, rồi independent review và
Leader acceptance trên source tích hợp. Cần review Tuấn; source CI đúng final head ghi ở PR.
Không chứng nhận API24/real device/screen reader/production HTTPS hoặc OCR quality.
