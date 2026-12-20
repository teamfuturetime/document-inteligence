# PaddleOCR raw adapter — #240

Native smoke trên Windows 11 Pro x64, Intel i7-11850H, backend Python 3.14.5 và worker Python 3.12.15 riêng, PaddlePaddle 3.3.1/PaddleOCR 3.6.0/PaddleX 3.6.0. Source sạch `f9acecbd265449f882c5649f2673d3d6ee169d9b`, pipeline SHA-256 `f62c944fce9e4f509dd8697da1dc61b492d82e5768cd0b6c1154a731050b5bce`.

| Input | Dòng nhận dạng | Dòng có score | Giây (gồm khởi động worker) |
| --- | ---: | ---: | ---: |
| HD04 | 21 | 21 | 19.548 |
| HD10 | 29 | 29 | 13.520 |
| Blank synthetic 600×500 | 0 | 0 | 5.335 |

Chạy `uv run --project backend --locked python scripts/verify_paddle_raw.py --output runtime/paddle-cpu/raw-smoke-240-final.json` sau khi chuẩn bị theo [#239](../../pipeline/paddle/README.md). Report SHA-256 `a80f457ce81bbe371316c5e5259b364135ca17b2221e7bdc24f448229163b5ec`. Hai ảnh được đối chiếu manifest hash trước inference; không đọc expected. Blank được tạo trong memory. Sáu file model được đối chiếu trước mỗi lượt, worker nhận PNG bytes, dùng CPU 4 luồng, tắt host check, offline hub flag và Python audit hook cấm socket/DNS. Không kiểm cô lập mạng ở cấp OS, không đưa output thô vào Git. Các con số là smoke workflow, không đánh giá field accuracy hay benchmark hiệu năng.

Worker phân biệt lỗi khởi tạo (PADDLE_MODEL_UNAVAILABLE), lỗi inference (PROVIDER_FAILED), timeout, output invalid và empty success. Các tests mock dùng response khai báo rõ: missing score null, lệch độ dài array, hash sai, thiếu runtime, timeout, phiên bản sai và output quá lớn đều có kiểm. Bản thân adapter chỉ trả raw Unicode line, polygon, score và provenance; chưa map source evidence hoặc đổi backend engine selection. #241 sẽ dùng raw output để ánh xạ source frame, giữ Tesseract mặc định.
