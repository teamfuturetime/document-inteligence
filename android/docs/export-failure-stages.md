# Phân biệt lỗi export JSON #287

MVP-04/MVP-05/MVP-06, DATA-01; kế thừa verifier/SAF/no-replay của
[#225](invoice-v2.md#json-export-v2-225). Không đổi backend schema, định dạng JSON,
provider OCR hay timeout. `ExportFailure` chỉ chứa phase, reason và cờ file có thể tồn tại;
không giữ exception text, URI, document payload hay thông tin tài khoản.

| Phase | Lỗi có kiểu / hành vi |
|---|---|
| CHOOSER | LAUNCH: không mở được nơi lưu; cancel picker vẫn không phải lỗi ghi |
| DOWNLOAD | TRANSPORT/DEADLINE/REJECTED, CONTRACT sai MIME/size/JSON/identity, SNAPSHOT hoặc SESSION; chưa gọi destination |
| DESTINATION | PERMISSION, IO, DEADLINE hoặc SESSION; không xác nhận thành công |
| POST_WRITE_VERIFY | SNAPSHOT/SESSION/CONTRACT/DEADLINE/TRANSPORT sau ghi; không EXPORTED, người dùng tự kiểm tệp |

`CreateDocument` có thể tạo/truncate tệp trước khi app tải JSON. Vì vậy mọi lỗi sau khi
nhận destination đều cảnh báo tệp có thể đã tồn tại hoặc ghi một phần, kể cả lỗi DOWNLOAD.
App không tự GET export lại, mở chooser lại, sửa/xóa destination hay phục hồi receipt cũ.
Reload/đối chiếu là GET detail, không replay export. Chỉ lần export chủ động mới có thể
sinh receipt mới. Buffer vẫn wipe trong finally; epoch/lease/current callback gates,
15 giây operation budget và bounded descriptor cleanup giữ nguyên.

Session failure xóa binding/snapshot như trước. Thông báo đã che dữ liệu chỉ được đọc qua
key chính xác của owner/backend/target generation; context mới không thấy lỗi hoặc receipt
cũ. UI dùng resource tiếng Việt và live region, không hiển thị exception của backend/provider.

## Kiểm thử có kiểm soát

JVM: `ExportFailureStagesTest` kiểm phase/reason, timeout, wipe, callback cũ,
chooser cancel/launch và session key. Compose `ExportFailureNoticeTest` kiểm các thông báo,
warning sau ghi và không lộ canary. Các ca này không phải OCR hay DocumentsUI thật.

Fixture mới chỉ chạy khi opt-in, bind loopback và runtime mới:

```sh
PYTHONPATH=backend/src:pipeline/src:backend/tests python backend/tests/android_export_failure_server.py \
  --runtime /tmp/issue287-export-failures --port 18198 --controlled-failures
```

Fixture kế thừa HTTP/auth/CSRF/CAS/SQLite của invoice export, toàn bộ dữ liệu synthetic,
provider unconfigured, không OCR/Google. Control chỉ có trong test server, không route production.
Fault DOWNLOAD 503 không gọi export domain; fault CONTRACT sửa response sau khi backend tạo
artifact, không sửa DB. Fault POST_WRITE chỉ được arm sau destination.write và tiêu thụ một lần.
`/__export287/stats` đếm cả request bị fault; stats invoice gốc đếm domain export thật.

Với API36 AVD riêng và `invoiceExportBaseUrl=http://10.0.2.2:18198`, chạy:

- `InvoiceExportFailureStagesTest`: download/contract không mở hoặc truncate file sentinel;
  destination IO; post-write transport/contract, CAS đổi revision thật và session hết hạn thật;
  so raw bytes, một export GET và không receipt giả.
- `InvoiceExportIoFailureTest`: ContentProvider từ chối quyền, held descriptor quá deadline,
  release muộn vẫn đóng descriptor và không ghi buffer đã wipe.
- `InvoiceExportDocumentsTest`: actual DocumentsUI save/cancel, byte equality và receipt.
- Các regression `InvoiceExportResponseRaceTest`, `InvoiceExportV1CompatibilityTest`,
  `ExportDestinationTest` và `InvoiceExportWireTest` giữ bằng chứng owner/late/HTTP/success.

Chỉ test provider được sở hữu tệp synthetic riêng; actual DocumentsUI helper chỉ dọn file
chính nó tạo. Không dùng fixture này để đánh giá OCR/Paddle, API24, release hoặc thiết bị thật.
Xem [runbook export](review-export-testing.md) cho setup APK/AVD và khôi phục settings.
