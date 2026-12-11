# #121 — packet chuẩn bị và dependency trên main

Ngày08/12/2026; Trí/congtri2103, có Codex hỗ trợ. Reviewer dự kiến
**Tuấn/tuanqtb123-creator**; chưa có independent review cho packet này.
[PR124](https://github.com/teamfuturetime/document-inteligence/pull/124), Refs #121; giữ issue mở.

## Kết quả

**Chuẩn bị công cụ/tài liệu đã kiểm. Native acceptance trên main: NOT_RUN, đang Blocked.**
Fetch origin/main và kiểm checkout detached sạch
`f54e180393e65b187a5eec45d0dd62159b810b8d`. Cả bốn approved dependency heads
#106/#107/#110/#108 chưa là ancestor của main;12 source paths bắt buộc chưa có.
Gate exit2/`BLOCKED`, không build/chạy app hay inference. Template validation exit2/
`INCOMPLETE`,10ca NOT_RUN, không có PASS hoặc quyết định nghiệm thu tự động.

[Receipt](../evidence/android-121-preparation-2026-12-08.json) giữ SHA/tool/plan và hash XML,
dependency/path chi tiết, kết quả template, các lượt lỗi và limitations. Source công cụ tại
`c04017ed4ceba7d07d9a2e7ba41eae431cde108d`; commit bổ sung report/receipt này chỉ đổi tài liệu.
Không lấy SHA của nhánh chuẩn bị làm SHA app. Ref freshness được kiểm bằng fetch của lượt này;
tool tự nó chỉ đọc local refs, không chứng nhận trạng thái GitHub hoặc permission merge.

## Đã kiểm

| Kiểm tra | Kết quả thực tế |
| --- | --- |
| `pytest backend/tests/test_android_acceptance.py -q` cuối | 66PASS,0fail/error/skip; disposable Git histories và synthetic artifact fixtures, không native |
| `ruff check backend scripts pipeline` | PASS |
| `ruff format --check backend scripts pipeline` | PASS |
| `scripts/check_repository.py`, `git diff --check` | PASS |
| `pytest backend/tests pipeline/tests -q` | 589PASS/9FAIL do sandbox cấm bind loopback; không gọi toàn lượt là xanh |
| `pytest backend/tests/test_worker_process.py -q` khi cho phép loopback | 10PASS/0fail/error/skip; bao gồm9ca bị chặn và1ca đã pass, không cộng thành599ca độc lập |
| Gate trên actual main | BLOCKED theo thiết kế; không phải native failure hoặc native PASS |
| Validate template trên actual main | INCOMPLETE theo thiết kế; chưa có runtime evidence |
| Android build/lint/JVM/emulator/OCR của #121 | NOT_RUN vì main chưa đủ implementation |

Dùng Python3.14.5/venv dependencies đã có; `PYTHONPATH=backend/src:pipeline/src` từ checkout
chuẩn bị để tránh import editable source cũ. Các test mới không chạy model/inference/backend.
CI trên head cuối phải đọc riêng từ PR124; CI Android compile/JVM cũng không thay native runtime.

Một lượt focused trước đó có65PASS/1setup ERROR ở `git update-ref` trong disposable repository,
exit128 không có stderr hữu ích. Lệnh đó chạy lại trực tiếp trên cùng fixture thành công; không
có bằng chứng đủ để quy nguyên nhân cho app hoặc Git bug. Đã bổ sung capture stderr và
timeout15s cho helper; lượt focused cuối66PASS, không đổi assertion, retry tự động hoặc skip.
XML lỗi và XML thành công đều giữ ngoài Git và có hash trong receipt.

## Bàn giao để tiếp tục

[Matrix/runbook](../testing/android-session-recovery-121.md) chia10ca và nêu coverage gap.
[Fault probes](../testing/android-121-fault-probes.md) mô tả các phép đo chưa được chứng minh:
lost accepted202 ACK/explicit same-key retry, offline trước POST/GET-only recovery và late
ACK/401 sau đổi owner. Mô tả này chưa thay implementation/test artifact thực.

1. Tuấn review độc lập phần chuẩn bị của PR124: tính đúng của gate, matrix, typed observations,
   provenance/artifact checks và cách phân biệt native với controls. Không tự approve PR của Trí.
2. Leader/canhtungdz quyết định tích hợp các dependency Android; chưa có quyền hoặc hành động
   merge trong task này. Nếu dependency head/cách merge đổi, đối chiếu correction trước sửa plan.
3. Sau integration, Trí tạo checkout sạch từ main thực, gate trước/sau, hoàn thiện và chạy các
   probe còn thiếu, thu native packet #121 rồi Tuấn review. Không copy historical counts vào packet.
4. UI/system picker/review/export thuộc #122 của Tuấn; Trí review và tổng hợp hai packet ở #100
   sau khi đối chiếu SHA/delta. Không xác nhận Tuấn đã nhận việc hoặc đã review thay Tuấn.

Không có camera/PDF picker/background upload/real-device/API24/TalkBack conformance,
production signing/deploy hoặc OCR quality/holdout claim trong lượt chuẩn bị này.
