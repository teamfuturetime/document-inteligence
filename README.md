# Document Intelligence · OCR tiếng Việt

[![Product CI](https://github.com/teamfuturetime/document-inteligence/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/teamfuturetime/document-inteligence/actions/workflows/ci.yml) [![Android CI](https://github.com/teamfuturetime/document-inteligence/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/teamfuturetime/document-inteligence/actions/workflows/android.yml) [![Latest Release](https://img.shields.io/github/v/release/teamfuturetime/document-inteligence)](https://github.com/teamfuturetime/document-inteligence/releases)

![Python](https://img.shields.io/badge/Python-3.14-155e75) ![FastAPI](https://img.shields.io/badge/FastAPI-API-155e75) ![React](https://img.shields.io/badge/React-19-155e75) ![TypeScript](https://img.shields.io/badge/TypeScript-web-155e75) ![Kotlin](https://img.shields.io/badge/Kotlin-Android-155e75)

Đọc hóa đơn tiếng Việt và đơn đề nghị từ ảnh hoặc PDF một trang. Người dùng xem ảnh gốc bên cạnh dữ liệu trích xuất, sửa từng trường, lưu nháp và xác nhận bản dùng để xuất báo cáo.

[Bắt đầu](#bắt-đầu-từ-checkout-sạch) · [Kịch bản demo](#luồng-hóa-đơn-có-thể-thử-ngay) · [Ảnh giao diện](docs/demo/README.md) · [Khắc phục lỗi](docs/operations/troubleshooting.md) · [Changelog](CHANGELOG.md)

[![Sửa số lượng và đối chiếu hóa đơn HD04 trong Chromium](docs/demo/05-items.png)](docs/demo/README.md)

*Web trên Chromium với HD04 synthetic và phản hồi Google mô phỏng. Nhãn `Local · 0.6.0` thuộc giao diện web. Backend tại thời điểm chụp là `0.12.0`. [Xem cả chín bước](docs/demo/README.md).*

## Chọn cách xử lý

| Chế độ | Dữ liệu và kết quả |
|---|---|
| Local · Tesseract | Mặc định, chạy tại backend với vie/eng. Hóa đơn v1 gồm số, ngày, người bán, tổng tiền và tiền tệ. Đơn đề nghị có bảy trường. |
| Local · PaddleOCR | Profile CPU thử nghiệm cho hóa đơn v1. Kiểm tra capabilities trước khi tải hoặc chạy lại. [Phạm vi thử nghiệm](docs/reports/paddle-experiment-decision-247.md). |
| Server · Google AI Studio | [Cấu hình Gemini/Gemma](docs/operations/gemini-invoices.md) riêng trên backend. Chỉ chọn Server và bấm xử lý khi được phép gửi ảnh ra ngoài. Mỗi lần chạy lại cần quyền gửi mới. |

Hóa đơn **v2** có thông tin chung, các dòng hàng và tổng thanh toán. Mỗi dòng giữ mã, tên, đơn vị, số lượng, đơn giá và các khoản tiền. Hai dòng trùng mã vẫn độc lập. Ô đã xóa giữ `null`, số 0 vẫn là dữ liệu. [Contract và ví dụ](contracts/README.md).

## Web và Android

- [Web](frontend/README.md) quản lý tài liệu, xem lịch sử, chạy lại OCR và [xuất JSON, XLSX, DOCX, PNG hoặc PPTX](docs/product/export-runbook.md) từ revision đã xác nhận. Chọn định dạng rồi bấm xuất. [Nghiệm thu #140](docs/reports/export-post-merge-140.md) còn bước bàn giao.
- [Android](android/README.md) dùng cùng API để gửi ảnh, xem lịch sử, sửa hóa đơn và lưu JSON qua DocumentsUI. OCR chạy ở backend. Xem [kiểm tra Google và v2](docs/testing/android-google-227.md) và [điều kiện dùng Local Paddle](android/docs/local-paddle-admission.md).

## Kiến trúc

```mermaid
flowchart LR
  Web[React + TypeScript] --> API[FastAPI]
  Mobile[Android Kotlin] --> API
  API --> D[DocumentService]
  D --> DB[(SQLite)]
  D --> FS[Kho tài liệu local]
  Worker[Worker] --> D
  D -->|Local| P[DocumentPipeline]
  P --> L[Tesseract hoặc PaddleOCR]
  D -->|Được phép gửi| G[read_invoice]
  G --> GA[Google AI Studio]
```

[Kiến trúc chi tiết](docs/product/architecture.md) · [Quyền sở hữu](docs/architecture/ownership-matrix.md) · [Backend](backend/README.md)

## Kế hoạch và đóng góp

Theo dõi [milestones](https://github.com/teamfuturetime/document-inteligence/milestones) và [issues](https://github.com/teamfuturetime/document-inteligence/issues). M1–M3 bao gồm nền local, định dạng, review và quyền truy cập. M4 theo dõi Android, M5 nghiên cứu OCR, M6 nghiệm thu và phát hành. Các mốc #82–85 theo dõi lần lượt extraction, confidence, độ ổn định và nghiệm thu web.

Nền kế thừa `nhatquang@a03ea30` qua [PR #3](https://github.com/teamfuturetime/document-inteligence/pull/3). Xem [người đóng góp](https://github.com/teamfuturetime/document-inteligence/graphs/contributors), [quy trình nhóm](docs/team/github-collaboration.md), [tài liệu](docs/README.md) và [các bản phát hành](https://github.com/teamfuturetime/document-inteligence/releases).

## Bắt đầu từ checkout sạch

Cần Git, Python 3.14.5 (uv có thể cài theo `backend/.python-version`), uv 0.12.22, Node 24.16.x + npm 11.13.x, và Tesseract 5 trên PATH. Không cần PostgreSQL, API key hay GPU. Lần cài dependencies/models cần mạng; inference không tải model.

Các lệnh dưới dùng `python`; trên macOS/Linux nếu không có alias này, dùng `python3`. uv chọn Python backend theo pin, không cần sửa Python toàn máy.

Clone nền chung từ `main`:

```sh
git clone https://github.com/teamfuturetime/document-inteligence.git
cd document-inteligence
git switch main
python scripts/dev.py setup
python scripts/dev.py models
```

Với clone đã có sẵn, giữ các thay đổi local trên đúng nhánh trước, rồi `git fetch origin`, `git switch main`, `git pull --ff-only origin main`. Tạo nhánh task mới từ main theo [CONTRIBUTING](CONTRIBUTING.md); không dùng nhánh cá nhân cũ làm nền mặc định. [Trạng thái bàn giao GitHub](docs/github-publication.md) ghi các mốc đã tích hợp; theo dõi phân công hiện hành tại [issue #15](https://github.com/teamfuturetime/document-inteligence/issues/15).

`setup` cài đúng lockfiles và chỉ tạo `.env` khi chưa có; không ghi đè cấu hình cũ. File mẫu chọn `DOCINTEL_PROVIDER_MODE=tesseract`. Nếu giữ `.env` cũ, kiểm tra provider và runtime path. Nếu Tesseract không ở PATH, đặt `DOCINTEL_TESSERACT_EXECUTABLE` bằng đường dẫn cài thật. `models` tải vie+eng (~4,7MB), kiểm SHA256 và lưu dưới `runtime/` đã ignore.

Trước khi chạy app sau clone/pull, dùng `python scripts/dev.py doctor` hoặc thêm `--json --runtime runtime/app` để kiểm toolchain/config/runtime offline chỉ đọc. Không tự migrate, tạo DB hoặc tải models; xem [doctor và exit codes](docs/operations/doctor.md).

`scripts/dev.py` tìm executable trên PATH trước khi gọi subprocess, gồm launcher `npm.cmd` trên Windows; các lệnh setup/frontend/check/e2e vẫn dùng cùng entry point trên. Đường dẫn executable được chuyển thành tuyệt đối theo thư mục caller trước khi child chuyển về repo root, nên PATH tương đối có khoảng trắng vẫn hoạt động. Nếu báo `Executable not found on PATH`, kiểm `uv`/`npm` trong chính terminal đó rồi mở lại terminal sau khi cài công cụ. Không cần bật shell hoặc đổi lockfile để chạy npm. CI có job **Windows launcher checks** chạy setup, regression và frontend checks trên Windows thật; regression PATH tương đối chạy `shutil.which` và subprocess thật, mock chỉ kiểm thêm các entry points/arguments.

Chạy hai terminal từ repository root:

```sh
python scripts/dev.py backend
```

```sh
python scripts/dev.py frontend
```

Mở **http://127.0.0.1:5173**, chọn **Xử lý tài liệu**. API docs: http://127.0.0.1:8000/docs. Health `/api/v1/health` chỉ báo tiến trình; kiểm `/api/v1/capabilities` có `ocr_ready=true`. Một backend/worker cho mỗi runtime DB; không thêm `--workers` để vượt lock.

Ứng dụng hỗ trợ **session opt-in** trong cùng app; mặc định vẫn `local` không đăng nhập.
Muốn dùng nhiều tài khoản, theo [hướng dẫn tài khoản/migration](docs/operations/auth-ownership.md)
để backup runtime cũ, tạo user offline và bật profile đúng cookie/origin. Không tự gán tài liệu
legacy cho người đầu tiên đăng nhập; đây chưa là cấu hình triển khai public.

## Luồng hóa đơn có thể thử ngay

```mermaid
flowchart LR
    A[Upload PNG/JPEG/PDF] --> B[SQLite job queue]
    B --> C[Bounded preprocessing + Tesseract vie/eng]
    C --> D[Extraction + immutable prediction/evidence]
    D --> E[Review fields + save revision]
    E --> F[Backend validation + confirm]
    F --> G[Export latest persisted confirmed JSON/XLSX/DOCX/PNG/PPTX]
```

1. Chọn hóa đơn, nguồn synthetic, ảnh `data/product/images/hoa_don_007.png`; xác nhận chính sách dữ liệu rồi upload.
2. Đợi OCR, đối chiếu vùng nguồn và sửa các trường. Thử xóa seller, lưu nháp, tải lại: giá trị null phải còn; chưa được xác nhận.
3. Điền lại theo ảnh, lưu, **Xác nhận bản lưu**; chọn **Định dạng xuất** rồi bấm nút xuất tương ứng (mặc định **Xuất JSON đã xác nhận**). Server kiểm run/revision; không lấy dữ liệu form chưa lưu. Xem [nội dung từng format và troubleshooting](docs/product/export-runbook.md).
4. Mở hai tab và lưu cùng revision để thấy 409; chạy OCR lại vẫn giữ lịch sử cũ. [Demo/backup/troubleshooting](docs/product/runbook.md).

## Kiểm tra trước PR

```sh
python scripts/dev.py check
python scripts/dev.py ocr
npm --prefix frontend exec -- playwright install chromium
python scripts/dev.py e2e
```

- `check`: offline backend/API/SQLite, contracts/data integrity, frontend static/component/build, frozen evaluator regression; không cần Tesseract/API key.
- `ocr`: chạy OCR thật + HTTP workflow, null/invalid input, conflict, export, history và restart. Thiếu engine/model thì fail, không skip/fallback.
- `e2e`: Chromium thật, backend native/SQLite tạm và Vite riêng; không tái dùng server/runtime đang mở. Cần models và browser đã cài.

## Dữ liệu và đánh giá

[Quy trình tái lập](docs/demo/README.md#tái-lập) · [Bằng chứng API đã có](docs/evidence/gemini-invoices.md). Fixture chỉ kiểm contract.

Benchmark mới, output phải là thư mục chưa tồn tại:

```sh
uv run --project backend --locked python scripts/evaluate_model.py --split test --output runtime/evaluation/my-test-run
```

Mỗi số liệu phải đi cùng dataset/engine/model/config/source SHA. `evaluation/runs/2026-10-24-test-frozen` là bằng chứng Windows Tesseract5.4 của nền này; không lấy baseline core Tùng/solo làm metric ở đây. Frozen evaluator replay không phải inference mới. [Kiểm chứng consolidation](docs/consolidation-verification.md) ghi các lượt thực sự chạy.

## Phạm vi và giới hạn

Hóa đơn header/tổng tiền: invoice_number, invoice_date, seller_name, total_amount integer VND, currency. PNG/JPEG hoặc PDF một trang; mặc định 5MiB/16M pixels, deadline pipeline30s, tối đa5 pending/running jobs và một worker. Nhận body có tổng deadline 30 giây, tối đa hai upload đang nhận/tiền xử lý/lưu; đường chạy chuẩn giới hạn Uvicorn 16 connection/task. [Receive/admission, lỗi và giới hạn ingress](docs/operations/upload-ingress.md). PDF raster local ở 200 DPI, tối đa 8192 px mỗi chiều, dùng chung giới hạn pixel. Xem [hướng dẫn PDF](docs/operations/single-page-pdf.md). Local v1 chưa hỗ trợ nhiều trang, chữ viết tay hoặc bảng hàng. Evidence/confidence là heuristic chưa calibrated; người dùng vẫn phải đối chiếu ảnh.

Mặc định local một người dùng; có thể bật session và quyền theo chủ tài liệu theo hướng dẫn trên.
Chỉ synthetic/sample có quyền, không hồ sơ thật hoặc triển khai công khai. Đơn đề nghị 7 trường
và autosave/recovery theo owner tiếp tục hoạt động trong cùng app. PDF một trang tuân theo
[ADR0010](docs/decisions/0010-single-page-pdf.md). CCCD, đơn sinh viên và VLM/OCR.space theo
[kế hoạch port](docs/consolidation-plan.md).
[Bài tập VT-042..046](homework/README.md) giữ tại nguồn lịch sử.

## Cấu trúc và nguồn chuẩn

| Đường dẫn | Vai trò |
|---|---|
| `frontend/` | React/TS/Vite, upload/source/review/history và API types được sinh |
| `backend/src/docintel/` | API, domain nguồn chuẩn, use cases, SQLite migrations, storage/worker |
| `pipeline/src/document_pipeline/` | Preprocess/OCR/extraction; không đọc gold hoặc import web/DB |
| `contracts/` | JSON Schema/OpenAPI/examples sinh từ domain, không sửa tay |
| `data/` + `evaluation/` | Synthetic fixtures/product dataset và evaluator/native evidence tách riêng |
| `scripts/` | `dev.py` là entry point dev/check; generators/native/evaluation/backup helpers |
| `runtime/` | DB/uploads/models/cache/reports local, ignored, không commit |

[CONTRIBUTING](CONTRIBUTING.md): main → nhánh ngắn → PR → checks → review. [Tài liệu hiện hành](docs/README.md), [audit](docs/repository-audit.md), [migration](docs/consolidation-plan.md), [bản đồ mã](docs/codebase/STRUCTURE.md). Docker local trong runbook là đường tùy chọn; chưa được coi đã chạy nếu chỉ kiểm YAML.
