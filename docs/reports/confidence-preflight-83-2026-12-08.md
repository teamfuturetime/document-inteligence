# Confidence validation preflight · #83

## Phạm vi và gate

Chuẩn bị công cụ cho #83; chưa nghiệm thu policy trên candidate cuối. OCR #81 và extraction #82 chưa freeze, nên chưa chạy profiling native validation hoặc chọn threshold. Production vẫn dùng 0,5. Không đọc holdout để chọn policy; manifest verification chỉ kiểm membership/hash của dữ liệu đã khai báo.

## Lỗi và thay đổi

Selector cũ chấp nhận predictions trùng/thiếu mẫu, lẫn ID holdout, sai manifest hoặc lẫn candidate. Năm regression âm ban đầu đều thất bại trên mã cũ: CLI vẫn ghi selection. Preflight nay yêu cầu toàn bộ validation split đúng một lần, report/input/annotation đúng manifest, cùng source sạch/config/model/rules/confidence và no-score config có hash đúng. Các đầu vào sai bị từ chối trước metrics/output.

Report thêm version `validation-policy-selection-1.1.0` và SHA-256 report nguồn. Từng threshold giữ support và counts per-field, absent/extra-fill cùng confidence buckets từ evaluator hiện có. Grid và quy tắc chọn threshold không đổi; confidence vẫn heuristic, không phải xác suất được calibration.

## Quy trình sau khi dependencies hoàn tất

1. Ghi source SHA sạch, model hashes, config, rules/confidence versions của candidate #81–82 và các PR đã tích hợp.
2. Chạy inference model trên validation cố định với `minimum_field_ocr_score=0`, lưu report/predictions cùng run. Gold chỉ dùng trong evaluator, không truyền cho inference. Không dùng fixture nếu native provider lỗi.
3. Chạy `scripts/select_confidence_policy.py --run-dir <validation-run> --output <new-selection.json>` từ cùng source; output phải mới. Kiểm source hashes, support từng trường, unreadable/absent, false fill và trường đúng bị abstain ở từng threshold.
4. Nếu không có threshold eligible, ghi rõ chưa có lựa chọn. Support nhỏ hoặc template lặp không chứng minh generalization; không đặt quality target mới thay chủ trì.
5. Chỉ đề xuất đổi production threshold bằng PR có evidence/version/tests. Chạy nghiệm thu #84–85 sau integration; giữ issue #83 mở cho đến khi đáp ứng acceptance thực tế.

## Kiểm chứng

Tests dùng cached predictions synthetic tạo từ validation annotation để kiểm selector; không phải inference, benchmark hay bằng chứng chất lượng model. Regression bao gồm duplicate, missing, holdout ID, manifest, candidate, input, cached gold, dirty source, fixture source, score config, support count và split. Ca support kiểm một trường đúng bị abstain làm giảm đúng một true positive, support giữ nguyên và bucket phù hợp. Kết quả checks đầy đủ được ghi trong PR sau khi chạy.

Checks local trên source sửa: `python3 scripts/dev.py backend-check` PASS — Ruff check/format, 554 backend/pipeline tests (71,99s), contracts29, data6fixtures/150samples, repository129Markdown. Focused selector14tests PASS. `verify_product.py --output runtime/verification/issue83-native.json` PASS20 native workflow checks; `evaluate_fixtures.py` PASS, chỉ contract fixture và không là benchmark. Native report ghi source trước commit protocol/support còn dirty; pipeline/config/rules không đổi, không dùng lượt này làm candidate profiling. `git diff --check` PASS. Product CI/review vẫn cần đúng head PR.


## Sửa theo review R127-01/R127-02

Selection tooling version1.1.1 kiểm cấu trúc field bằng Prediction DTO của producer,
unique/schema membership và score hữu hạn trong [0,1], không nhận bool/string.
Score null hoặc không khai báo giữ nghĩa thiếu confidence; threshold0 không làm mất
correct-present hợp lệ. Provenance bắt buộc có mặt trên report và mọi record: source
commit/hash đúng dạng, version không rỗng, config hợp lệ, clean source và model hashes
vie/eng đầy đủ. Đây là kiểm cache tự khai báo, không phải chứng thực execution bằng mật mã.

18 ca regression mới RED trên mã trước sửa (14 ca cũ PASS); sau sửa focused32 PASS.
Full backend/pipeline584 PASS, Ruff/contracts29/data6fixtures+150samples/repository141
PASS bằng Python venv hiện có với PYTHONPATH trỏ checkout này. Sau bổ sung bốn ca
biên score0/1/null/missing, focused36 PASS; kết quả full584 nêu trên thuộc lượt trước
bốn ca bổ sung, không relabel thành588. Native workflow và candidate profiling chưa chạy
lại trong lượt sửa này; không đổi production threshold/models/gold hoặc nghiệm thu #83.
