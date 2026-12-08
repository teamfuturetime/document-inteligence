# Stability baseline · #84 · 08/12/2026

## Kết luận và giới hạn

Baseline trên main `f54e180393e65b187a5eec45d0dd62159b810b8d` sạch đã PASS các kiểm tra dưới đây. Đây là chuẩn bị độc lập cho #84; gate nghiệm thu candidate cuối **BLOCKED** bởi #81–83. Không đổi cấu hình, model, schema hoặc gold. Không đánh giá holdout, không đo accuracy hay cam kết load SLA. Docker/Windows và nghiệm thu trên candidate cuối chưa được chạy. Native backup→restore baseline được bổ sung riêng bên dưới, đúng source sau sync main.

## Môi trường và nguồn

macOS 15.8.3 arm64, Python 3.14.5, Pillow 12.3.0, Pydantic 2.13.5, Tesseract 5.5.2; native vie+eng thật, không fallback fixture. Model revision `87416418657359cb625c412a48b6e1d6d41c29bd`; PDF dùng pypdfium2 5.15.2 / PDFium 159.0.8149.0@sourcebuild-toolchained, raster 200 DPI. Config PSM6, scale1, rotation0, autocontrast=false, score0,5, OCR timeout30s, upload5MiB/16M pixels.

- `pipeline_source_sha256`: `"e1c5c460d1bd6f5bc4564565ce031797e85f4a4ea2b6f69fe187b6a84f67bf48"`
- `config_sha256`: `"3615bd047d1f1e3897482040368f991002d12cfc9bc2e8a9591e871308d1b5ff"`
- `rules_sha256`: `"10e7c040a535cbdbeac240f68a24d0f7149041619d131ec190e6a2d5937eebcd"`
- `model_sha256`: `{"vie": "79df64caf7bcfb2a27df5042ecb6121e196eada34da774956995747636d5bfa1", "eng": "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2"}`

## Lệnh và kết quả

Đặt `DOCINTEL_TESSDATA_DIR` trỏ model lock đã tải, rồi chạy từ source nêu trên:

| Lệnh | Kết quả | Phạm vi |
|---|---|---|
| `python3 scripts/dev.py backend-check` | PASS; 540 tests trong 66,73s | Ruff check/format, backend/pipeline tests; contracts 29, data 6 fixtures/150 samples, repository 128 Markdown |
| `uv run --project backend --locked python scripts/verify_product.py --output runtime/verification/issue84-local.json` | PASS 20 checks | Native HTTP image/PDF, reviewed-null, conflict, confirm/export, stale run, restart persistence |
| `uv run --project backend --locked python scripts/verify_product.py --auth-mode session --output runtime/verification/issue84-session.json` | PASS 26 checks | Thêm login/CSRF/logout, owner isolation, idempotency namespaces và session/PDF history |
| `uv run --project backend --locked python scripts/check_worker_lifecycle.py` | PASS 3 checks | Native worker trên runtime tạm |
| `uv run --project backend --locked python scripts/check_upload_ingress.py --output runtime/verification/issue84-ingress.json` | PASS 6 cases | POSIX loopback HTTP admission, provider unconfigured; không chạy OCR |

Ingress nhận 413 cho declared/chunked oversize, 429 khi hết slot, hai 408 cho receive deadline và 503 provider unavailable sau khi slot được tái sử dụng. Probe dùng receive timeout 0,5s, hai slot, Uvicorn16; active uploads và file/document count về0. Các thời gian/RSS chỉ mô tả lượt này, không phải budget nghiệm thu mới. Native workflow có notification-failure injection có chủ đích; không coi dòng log đó là workflow thất bại. Backend tests có fault doubles cho backup/restore/publication; không gọi đó là native restored-OCR roundtrip.

## Dấu vết artifact

Reports gốc lưu ngoài Git trong `runtime/verification/`; SHA-256 để đối chiếu, không commit DB/uploads/runtime. Thời điểm native local/session là 12:00:32/12:00:38 UTC ngày08/12/2026; ingress 12:00:41 UTC.

- `issue84-ingress.json`: `c995d8694d2e04398a6912dd759aba01772ab5711b4abce57c603b7811c05151`
- `issue84-local.json`: `25388c09feace01427b9e13a7aa593036241e89c8baf0fe6580bbd6d9edbd0a3`
- `issue84-session.json`: `ed82c6320f6d2e9e08aa3007e4e376e219642dfa0ab19fa4276fa3c5a02a7477`
- `issue84-worker.log`: `ff591256e412eec188509cba7bb90ea2a5542d3c2e0ffd536fec4f4c3780e80b`

## Bổ sung native session backup→restore

Probe một lượt trên checkout sạch `3e74d32474664fc7aef110d20638be42029bc96c` (nhận main3c89ca3, pipeline/config/rules vẫn như baseline): `backend/.venv/bin/python /private/tmp/docintel84-restore-probe.py` PASS **8 checks**, hai lượt native vie+eng trên ảnh synthetic `hoa_don_007.png`. Đây là ASGI/TestClient trong process, không phải probe TCP/load hoặc emulator.

Trong runtime tạm riêng, tạo hai account synthetic chỉ trong bộ nhớ/SQLite tạm; tạo một document confirmed và một draft có `is_reviewed=true, reviewed_value=null`. Đóng app trước backup, dùng helpers production `backup`, `verify_backup`, `restore` vào đích mới. Sau mở lại session app trên restored runtime: owner đọc đúng document/run/revision/review/history, non-owner nhận404 cho document/export; confirmed export giữ business payload (loại riêng `exported_at` do mỗi lượt tải tạo mới); bốn file source/preview byte-identical, không mang `backup.json` vào runtime. Runtime/account/DB được dọn theo TemporaryDirectory, không đưa vào Git.

Probe ban đầu chụp history trước export nên comparison fail do event `exported` hợp lệ. Đã xác định đúng cơ chế audit, chuyển snapshot sau export và trước backup; giữ so sánh history nguyên vẹn, không lọc/bỏ event để pass. Không có thay đổi runtime implementation hoặc expected repository tests.

SHA-256 raw report `runtime/verification/issue84-native-restore.json`: `9d614eb5460372b705ae40b4f0610eba467547e49eebe98cd7d9578f23885264`.
SHA-256 probe ad-hoc ngoài Git: `ec77283a88293969a906bb2c6c95d6617409d88a353084ccac286fce91c60e6c`. Đây là bằng chứng local của một lượt, chưa là helper/versioned test để tái lập trên máy khác. Model/config/source metadata nằm trong report gốc; không gọi đó là phép đánh giá OCR quality, Docker/Windows hoặc acceptance candidate cuối.

## Checklist candidate cuối

- [ ] #81 OCR, #82 extraction, #83 confidence tích hợp và source/model/config/rules hashes freeze.
- [ ] Chạy lại bộ native trên candidate cuối và ghi đúng SHA; không dùng baseline này thay thế.
- [ ] Native backup→verify→restore vào đích mới; kiểm owner, reviewed-null, run/revision, preview và confirmed export; giữ source/destination khi lỗi/lost ACK theo runbook.
- [ ] HTTP timeout/queue/restart/isolation và các regression phù hợp; ghi rõ fixture, native, platform và skipped/blocked.
- [ ] Product checks đúng head/merge SHA completed/success, independent reviewer và nghiệm thu #85.

Refs #84. Issue giữ mở đến khi candidate cuối được nghiệm thu. Runbook staging được sửa riêng qua #87; không đổi implementation chỉ để mở gate.
