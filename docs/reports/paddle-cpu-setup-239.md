# Evidence thiết lập Paddle CPU #239

Máy Windows 11 Pro x64, Intel Core i7-11850H, CPython 3.12.15 riêng. `uv pip sync --require-hashes --only-binary :all:` với [lock](../../pipeline/paddle/requirements-windows-x64.lock) đã cài 72 packages, import PaddlePaddle 3.3.1, PaddleOCR 3.6.0, PaddleX 3.6.0 thành công. Backend mặc định 3.14 không có module `paddle`; giữ nguyên lock backend. 6 artifact model (13.114.061 bytes) đã tải bằng lệnh setup rõ ràng và đủ SHA-256 theo [manifest](../../pipeline/paddle/models.json).

| Probe | Kết quả thực tế |
| --- | --- |
| `prepare_paddle_models.py --download`, rồi chạy không có `--download` | PASS, hash cả sáu file |
| `check_paddle_cpu.py` với interpreter đã khóa | PASS, hai model khởi tạo CPU/4 threads |
| `check_paddle_cpu.py --python` đường dẫn không tồn tại | Exit 1, missing interpreter |
| `check_paddle_cpu.py --root` thư mục model không tồn tại | Exit 1, missing det/inference.json |
| `check_paddle_cpu.py --python` venv CPython 3.12 trống | Exit 1, missing paddlepaddle |
| Focused asset/setup/network tests | 7 PASS |

Probe sử dụng `PADDLE_PDX_DISABLE_MODEL_SOURCE_CHECK=True` và Python audit hook cấm socket connect/DNS trong process. Khởi tạo thành công dưới guard này, kế thừa local paths. Chưa thực hiện ngắt card mạng toàn máy hoặc firewall-level native audit, vì sẽ ảnh hưởng người dùng và các công việc khác. Không coi Python-level audit là chứng minh OS network isolation tuyệt đối; #240 bổ sung inference thực và giữ guard. Không OCR hóa đơn trong lượt này.

Metadata package của PaddlePaddle, PaddleOCR, PaddleX ghi Apache license; OpenCV wheel ghi Apache 2.0, pypdfium2 ghi BSD-3-Clause/Apache-2.0 và dependency licenses; NumPy ghi license BSD-style. Không phân phối venv/weights, chưa hoàn thành audit toàn bộ transitive licenses. Thực hiện lại theo [runbook](../../pipeline/paddle/README.md). Rủi ro chữ Việt ở #238 vẫn đang chờ review, không thay production default.
