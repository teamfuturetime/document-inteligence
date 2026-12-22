# Backend

[Session và owner](../docs/operations/auth-ownership.md) áp dụng cả khi export và chạy lại. [Google](../docs/operations/gemini-invoices.md) cần consent. [Local Paddle](../docs/reports/paddle-native-backend-246.md) dùng profile riêng. Kiểm capabilities trước thao tác và trả lỗi nếu provider đã chọn không sẵn sàng.

FastAPI composition ở `src/docintel/api/app.py`; canonical product contracts ở domain/documents.py, fixture contracts cũ ở domain/models.py. HTTP routes không chạy SQL hoặc native OCR trực tiếp: DocumentService điều phối transaction/use case; LocalInferenceWorker xử lý persisted queue; storage quản lý server-generated paths; adapter chuyển inference DTO sang domain.

Cài, cấu hình và chạy theo [README gốc](../README.md) / `scripts/dev.py`; không duy trì chuỗi setup thứ hai. Một worker process cho mỗi runtime; process lock từ chối instance thứ hai.

DB/uploads/model ở runtime ngoài Git. Không đọc gold trong inference, không đổi machine prediction khi review và không export từ JSON client. Migration có version; từ chối DB mới hơn app. [Kiến trúc](../docs/product/architecture.md), [runbook](../docs/product/runbook.md), [contracts](../contracts/README.md).
