# Android recovery probes — 10/12/2026

Owner congtri2103, Codex hỗ trợ; reviewer tuanqtb123-creator còn pending. Refs #121,
cha #100, cùng PR #124. Đây là branch preflight, **không phải integrated-main acceptance**.
[Receipt và hashes](../evidence/android-recovery-probes-2026-12-10.json).

## Kết quả mới và phạm vi

- Lost accepted ACK: gateway thật đã nhận202/SQLite commit rồi test bỏ delivery trước
  ViewModel. App không biết ID observer; reconnect/bind không gửi lại, explicit retry dùng
  cùng operation/key/lease/input, cùng document/run và backend delta1.
- Known-document recovery: app giữ accepted ID; first poll được handshake, AVD package bị
  cắt mạng thật trước GET. Sau restore, explicit retry chỉ poll, không upload lại. Cửa sổ
  pre-upload riêng cắt mạng trước admission, backend delta0 cho tới explicit retry. Cả hai
  kiểm snapshot/restore firewall trong finally và network/session sử dụng lại được.
- Late owner: accepted A response thật được giữ qua cancellation/loginB; callback không
  trả resultA vào model mới, B vẫn dùng được và documentA trả404. Ca401 riêng dùng actual
  revoked-session response, giữ tại HttpURLConnection trước lease check; B không bị logout.

Counters upload đo tại gateway boundary và đối chiếu backend counts, không là TCP packet
capture. LostACK là injected delivery fault sau HTTP thành công; delayed callbacks là controls
có chủ đích. Backend/Tesseract/SQLite/ContentResolver và hai network cuts là thật.

## Source và lượt chạy

| Lượt | Source | Kết quả |
|---|---|---|
| Build debug/unsigned-release, lint debug/release, JVM | Cùng production source của main37408b3; fixture factory đã sửa |78JVM PASS,0fail/error/skip; instrumentation compiled |
| Năm probes mới | Tree sau được commit tại68fac9d |5/5native PASS; known-poll ban đầu dùng injected exception |
| Full native regression | Git-clean68fac9dfc4f6a59e9595627c873650d4cc4f9bd8 |90/90PASS,0fail/error/skip |
| Hai network windows thật | Tree được commit nguyên tại539a01c35201c7c4389f0ed098916011582f1822 |2/2native PASS, lintDebug PASS |

Không cộng5hoặc2lượt vào90testcase độc lập. Full90 là baseline trước khi đổi known-poll sang
actual network denial; hai ca bị ảnh hưởng đã kiểm lại. Java8 core8groups PASS chồng JVM,
không cộng vào78. Python Android focused78PASS gồm66preparation tests; Ruff check/format
backend/scripts/pipeline PASS. Log compile đầu thất bại do suspend read trong constructor
được giữ; sửa bằng suspend factory, không skip/suppress/nới timeout. SDK/Gradle cache tạm
cũ thiếu file; khôi phục từ Google/Gradle, dùng cache và AVD mới, không sửa toolchain pins.

Môi trường: macOS/ARM64, OracleJDK21.0.1 thực tế (không tự ghi21.0.10), Gradle8.13/AGP8.13.2,
SDK36/image revision2/BuildTools35.0.0, Emulator37.3.10, Tesseract5.5.2. Python fixture dùng
source main37408b3 và runtime synthetic mới, bind127.0.0.1. Model vie/eng và development
invoice007/test asset đã đối chiếu đúng SHA256 trong receipt; không đọc gold/holdout.

## Main gate và bàn giao

Main sạch37408b3e33d38808287ecde40fbff80d43d48db4 đã có ancestry106/107/110. Gate cũ còn
thiếu108 và ba runner/offline/process-death paths. Plan mới giữ các điều kiện đó và thêm
commit539a01c/probe paths của124: **BLOCKED**, main acceptance **NOT_RUN**. Inventory
existing chỉ là source đã commit; template main giữ NOT_RUN, không thay bằng PASS nhánh.

Tuấn cần review fault boundaries/counts/rules restore và artifact hashes. Người có quyền
quyết định integration108/124; sau đó chạy packet121 trên main sạch, đối chiếu với UI122
của Tuấn rồi tổng hợp100. Không đóng121/100/111, không tự approve/merge, không xác nhận
nhận việc hoặc UI acceptance thay Tuấn. Không có OCR-quality/real-device/API24/TalkBack/
production signing/HTTPS hoặc human/manual QA claim trong lượt này.
