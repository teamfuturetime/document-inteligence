# Kiểm tra native với recognition candidate #81

Đầu vào cho quyết định [#81](https://github.com/teamfuturetime/document-inteligence/issues/81), bổ sung cho [validation PR #195](https://github.com/teamfuturetime/document-inteligence/pull/195). Cùng verifier HTTP hiện hành chạy với control PSM 6 và candidate PSM 4 trên hóa đơn, đơn đề nghị và PDF synthetic, ở auth session. Đây là kiểm tra hồi quy luồng sản phẩm, không phải phép đo độ chính xác hoặc holdout.

## Kết quả ngày 18/12/2026

| Kiểm tra | PSM 6 | PSM 4 |
| --- | --- | --- |
| Native session workflow | 26/26 PASS | 26/26 PASS |
| Hóa đơn và đơn đề nghị native | PASS | PASS |
| PDF raster, evidence bounds, source checksum | PASS | PASS |
| Sửa null, CAS, confirm/export, restart | PASS | PASS |
| PDF reprocess, lịch sử read-only, owner isolation | PASS | PASS |

File báo cáo gốc: [control](../evidence/ocr-recognition-native-2026-12-18/control.json) và [candidate](../evidence/ocr-recognition-native-2026-12-18/candidate.json). SHA-256 theo thứ tự `15917f4ff49f0f5b393271376ddd3bcd5a9dd6f823ae2ce1b13bf80fae28c99d` và `b21b1d420e7693dc1ed9238540ddfef96f2a61c8e5d64efc8065a85ffd6093e2`. Source sạch `e86c85e5e64056019c88e62a0d930209fb89a2e5`. Tesseract 5.5.0.20241111, executable SHA-256 `ccd044d6cf16eaaad151260e1fcc5e3e1504cd1b8644e940b4f7ae3e315dd0d3`. Đối chiếu từng arm với receipt validation: config/model/engine/rules/pipeline/confidence đều khớp. Cả hai arm có cùng input hash cho từng loại tài liệu, model prediction source và cùng danh sách 26 assertions. PDF giữ frame `pdf_raster_pixels_top_left`. Mỗi lượt xử lý được ghi metadata dưới ngân sách cấu hình.

Verifier nhận file candidate rõ ràng, chỉ cho thay version/PSM so với giới hạn control và kiểm hash/config thật trong persisted metadata của ba loại tài liệu. Cấu hình được cấp vào service chỉ trong process kiểm tra; engine, worker, HTTP và storage thật. Notification failure trong một test được chủ động inject để kiểm persisted business event. Scripted review không dùng tính accuracy.

## Tái lập

```powershell
uv run --project backend --locked python scripts/verify_product.py --auth-mode session --output runtime/verification/issue81-native-control-clean.json
uv run --project backend --locked python scripts/verify_product.py --auth-mode session --recognition-config docs/ml/ocr-experiments/issue81-psm4.json --output runtime/verification/issue81-native-candidate-clean.json
```

Chuẩn bị đúng executable/models đã pin theo [giao thức recognition](../ml/ocr-experiments/issue81-recognition.md). Cả hai run dùng DB tạm của verifier và synthetic hiện có. Không đo SLA hoặc suy rộng sang tài liệu thật. Chưa có freeze/owner acceptance hoặc production promotion. Kiểm thử TSV/geometry/error-path trong suite backend/pipeline vẫn phải đạt trên bản tích hợp nếu đổi mặc định. #12 cần giữ tương thích invoice/application và chờ nghiệm thu #85 trước khi đưa provider hoặc document type mới vào sản phẩm; kết quả luồng native này là bằng chứng cho một phần dependency, không mở phase #12.
