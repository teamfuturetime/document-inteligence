# Khảo sát PaddleOCR CPU cho Local — #238

Nguồn nền `main@6afe1880`, [#237](https://github.com/teamfuturetime/document-inteligence/issues/237), [#238](https://github.com/teamfuturetime/document-inteligence/issues/238). Ngày khảo sát 20/12/2026. Mục tiêu là thêm tùy chọn OCR thử nghiệm cho hóa đơn, kế thừa [Tesseract #81](issue81-recognition.md) và quy trình review/export đã có. Tesseract vẫn mặc định; không thay Gemini/Gemma, Android, web, schema hoặc quy tắc trích xuất. Mọi so sánh là development synthetic, không dùng holdout để chọn model.

Pipeline hiện đọc PNG/JPEG/PDF, chuẩn hóa ảnh và trả `PreparedImage` kèm phép chiếu về nguồn, sau đó recognition → extraction → `InferenceResult` → domain backend. Adapter mới chỉ thay nhận dạng, giữ phần xử lý ảnh và extraction. Tham chiếu [service](../../../pipeline/src/document_pipeline/service.py), [preprocessing](../../../pipeline/src/document_pipeline/preprocessing.py) và [models](../../../pipeline/src/document_pipeline/models.py). Không tạo app hoặc API cạnh tranh.

## Môi trường và tương thích phiên bản

Máy khảo sát: Windows 11 Pro 64-bit, Intel Core i7-11850H, 8 core/16 logical processors, AMD64. Backend lock yêu cầu CPython 3.14 (`3.14.5` thực tế). `uv python list --only-installed` còn có CPython 3.12.15 x86-64. Metadata [PaddlePaddle 3.3.1](https://pypi.org/project/paddlepaddle/3.3.1/) có wheel Windows `cp312-cp312-win_amd64` (104.794.793 bytes) và `cp313`, không có `cp314`. Linux x86-64 cũng có wheel `cp312`; chưa chạy Linux. Không hạ Python của backend và không import Paddle vào process Python 3.14. Đề xuất venv riêng CPython 3.12 và worker IPC bounded, để cài mặc định/CI vẫn không cần Paddle.

Chọn thử `paddlepaddle==3.3.1` CPU, `paddleocr==3.6.0`, `paddlex==3.6.0`, theo [metadata PaddleOCR](https://pypi.org/project/paddleocr/3.6.0/) yêu cầu PaddleX OCR core 3.6.x. Dùng API v3.6 có tài liệu phiên bản cụ thể; không mặc định theo bản newest 3.8.0. Giải quyết transitive deps, khóa wheel/hashes và smoke test thật ở #239. Không suy ra tương thích native từ metadata wheel.

## Detector đề xuất

Chọn `PP-OCRv5_mobile_det` tại [model card và revision gốc](https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det/tree/0d63e78e2b680928f6b1747d76a08db6e645efb7). Metadata ghi weights 4.692.937 bytes. Detector chỉ định vị dòng chữ/polygon, không nhận dạng tiếng Việt. Ưu tiên model mobile cho máy CPU; không lấy tốc độ upstream làm số đo của DocIntel. Bật detector và recognizer, tắt tự xoay tài liệu, unwarp và orientation classifier để không tạo hệ tọa độ/preprocessing thứ hai. Dùng nguyên ảnh chuẩn hóa sẵn của pipeline và giữ cấu hình đối chứng cho #244.
