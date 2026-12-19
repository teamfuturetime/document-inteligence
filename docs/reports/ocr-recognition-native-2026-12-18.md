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

## Hồi quy sau khi tích hợp hóa đơn Google v2 (19/12/2026)

Backend và generated contracts đã thay đổi qua [PR #216](https://github.com/teamfuturetime/document-inteligence/pull/216) (app 0.7.0), trong khi pipeline Local vẫn giữ nguồn/config như receipt validation. Chạy lại cả hai arm trên checkout sạch `dc18955d1d42ba727f2926cdf3270f41cc79a4c1`, đã chứa main `e3420d6` và verifier của #196. Tắt Google rõ ràng bằng `DOCINTEL_GEMINI_ENABLED=false`, dùng cùng executable và model đã pin. Không gọi dịch vụ bên ngoài hoặc chạy lại evaluation/holdout.

| Arm | Kết quả native session | Artifact SHA-256 |
| --- | --- | --- |
| PSM 6 | 26/26 PASS | [control.json](../evidence/ocr-recognition-native-2026-12-19/control.json), `7575eb699a04b04a1ec2cc8a38c9f4d6f2b8d76fce4fb9c2c35ed39e68cdd62f` |
| PSM 4 | 26/26 PASS | [candidate.json](../evidence/ocr-recognition-native-2026-12-19/candidate.json), `4cad4250019733972a3bb2f3cb5303bfa6869d97183373b99750acea5439ddc3` |

Ba loại input có hash giống giữa hai arm. So từng persisted metadata với receipt #195 xác nhận engine/model/config/pipeline/rules/confidence hash khớp, source sạch, prediction source model, latency trong deadline và frame PDF đúng `pdf_raster_pixels_top_left`. Hai report chứa cùng 26 tên kiểm tra, bao gồm application, PDF, review null, revision, confirm/export, owner isolation, reprocess/history và persistence. Điều này bổ sung bằng chứng tương thích Local sau khi backend có Google v2, không thay kết quả accuracy validation hoặc quyết định freeze/đổi mặc định. Thời gian từ metadata dùng để kiểm ngân sách từng tài liệu của workflow, không dùng so sánh percentile hoặc tuyên bố SLA.
