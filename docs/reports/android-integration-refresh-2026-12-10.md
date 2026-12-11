# Android integration refresh — 10/12/2026

Refs #100 #111; PR #108. congtri2103/Codex; reviewer tuanqtb123-creator pending.
[Source/runtime/artifact receipt](../evidence/android-integration-refresh-2026-12-10.json).

## Kết quả mới

Git-clean `c0d7bc8cebcb7f2e7e34553eba83329045badef7`: clean debug/unsigned-release APK,
lint debug/release, **78JVM và88native PASS**,0failure/error/skip. Đây là execution mới,
không copy counts của8aeddbf. Full suite gồm actual system PhotoPicker/DocumentsUI,
null/0/save/reload/409/confirm, offline recovery, owner/lease và controlled provider/lifecycle
regressions; mỗi loại evidence giữ phân biệt theo testcase. Không phải human/manual QA.

Host process-death probe riêng PASS: READY trước force-stop, PID4187→4278, session/selection/
upload/review draft trong RAM được dọn và export không khả dụng. Backend read-only counts
27documents/27runs/52revisions/98events và fingerprint giữ nguyên trước/sau. Không cộng probe
vào88JUnit, không suy process death là server revocation. Stress/font lịch sử chưa chạy lại.

Lần probe đầu dừng ở run-as vì Gradle connected đã dọn package; xác minh package vắng,
cài lại debug/test APK cùng source theo runbook rồi chạy thành công. Giữ log failure riêng,
không thay source, assertions hoặc timeout. Cache SDK/Gradle tạm cũ thiếu file; khôi phục
công cụ chính thức vào thư mục riêng, không xóa cache/AVD hoặc dữ liệu người dùng.

## Source, môi trường và lệnh

Mergef9b5383 nhận main37408b3, chỉ kế thừa confidence preflight và docs; Android không đổi
so với141f756. Commitc0d7bc8 sau đó chỉ sửa hai tài liệu. Production Android/backend/pipeline/
contracts đối chiếu với main37408b3 không có delta; fixture Python cũng import từ checkout
main đó với runtime synthetic mới,127.0.0.1:18096/18098. Native port dùng Tesseract thật.

OracleJDK21.0.1 thực tế, Gradle8.13/AGP8.13.2, SDK36/BuildTools35.0.0/image revision2,
Emulator37.3.10/API36ARM64. Development invoice007/asset và models vie/eng khớp hashes
trong receipt; không đọc gold/holdout. Không ghi21.0.10 chỉ vì README/CI dùng phiên bản đó.

Đã chạy Gradle8.13 binary từ wrapper distribution đã kiểm checksum, với SDK/cache riêng:

```text
:app:clean :app:assembleDebug :app:assembleRelease :app:lintDebug :app:lintRelease
:app:testDebugUnitTest :app:assembleDebugAndroidTest
:app:connectedDebugAndroidTest
python3 android/tools/verify_process_death.py [explicit own AVD/runtime/evidence arguments]
```

Commands đầy đủ, exit codes, rawXML/log/APK và hashes nằm ngoài Git; sanitized receipt có
hash để đối chiếu. Repository/diff checks PASS. CI là nguồn riêng theo exact PR head;
compile instrumentation trên CI không thay local emulator execution.

## Còn chờ

PR107/110 đã vào main, kế thừa session và correction112/114. PR108 hết conflict, còn review
head mới và quyết định tích hợp. #121 probes/source ở PR124 có branch evidence riêng;
gate main giữ108/124/runner/probe paths và template vẫn NOT_RUN. UI122 thuộc Tuấn; Trí
review packet đó và tổng hợp100 sau đối chiếu cùng mainSHA hoặc delta. Không gọi fresh
branch88PASS là main100/121/122 acceptance, không tự approve/merge/close100/111.
