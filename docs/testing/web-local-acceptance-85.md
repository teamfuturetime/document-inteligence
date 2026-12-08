# Web local acceptance — #85

Thực hiện theo [acceptance #76](local-web-acceptance.md) và giữ IDs của
[ma trận tích hợp](integration-acceptance.md). Đây là checklist chạy và bàn giao;
không phải tuyên bố final candidate hoặc quyết định mở phase API.

Coverage và packet chuẩn bị có thể tích hợp qua PR riêng sau review/CI; việc tích hợp
đó không đóng issue #85. Nghiệm thu candidate cuối vẫn phải đủ các điều kiện bên dưới.

## Chuẩn bị và thứ tự

1. Chốt source tích hợp sau #81–#83 và stability #84; ghi SHA/dirty state,
   app/schema/export versions, Node/npm/Python/OS/browser, engine/models/config hashes.
   Không ghép kết quả từ nhiều feature branches rồi gọi một integrated candidate.
2. Kiểm #113/#109/#88 đã tích hợp hoặc ghi rõ Pending; giữ sample có quyền và runtime
   tạm, không dùng DB/uploads của người dùng. Không inference đọc gold hoặc chạy test holdout.
3. Chạy frontend-check, browser chính, auth, autosave, readiness/errors/keyboard
   theo README/config hiện có. Browser configs chạy tuần tự; thiếu engine/models là Blocked.
4. Chạy verify_product local/session; đối chiếu text/boxes trực tiếp trên preview.
   Ghi người/công cụ thực sự xem, viewport, zoom, sample và source SHA.
5. Reviewer tuanqtb123-creator kiểm packet theo yêu cầu owner. Review request không là
   review đã thực hiện; owner chốt gate sau acceptance và Product checks đúng head.

## Ma trận và cách ghi kết quả

| Ca | Coverage cần chạy | Nghiệm thu |
|---|---|---|
| O1/P1, U1–U3 | Native invoice PNG/JPEG/PDF; ingress/error suites | Upload hợp lệ, run native/provenance; lỗi và retry theo contract |
| O1/R1/C1 | Native application fixture_001 | 7 fields đúng schema, ID số0 đầu, explicit null/reload, confirm/export persisted |
| P1, MVP-03/04 | source-geometry helper + xem trực tiếp | 1280/390px, zoom100/150/200%; raster và SVG cùng frame, không bịa box thiếu evidence |
| R1/R2/A1/A2 | ReviewPanel, autosave browser | Null không fallback, late ACK giữ edit mới, CAS409 giữ draft và manual resume |
| O2/A2/S1 | Readiness, auth browser | Disconnect/cancel/no-replay, capabilities phục hồi,401 và đổi owner cleanup |
| C1/H1/X1 | Invoice/application/auth/native helpers | Confirm/export đúng persisted latest run/revision; history cũ chỉ đọc |
| N1/B1/B2/H1 | Stability packet #84 | Recovery/worker/restore và notification failure có evidence trên cùng candidate |
| MVP-04, ENG-04 | Keyboard/browser + reviewer | Dùng bàn phím, focus/error, mobile không tràn trang; confidence được giải thích bằng chữ |

Mỗi hàng ghi Pass/Fail/Pending/Blocked, SHA, command, sample, artifact/hash và giới hạn.
Native Tesseract khác HTTP/inference doubles; scripted correction khác machine prediction
metrics. Fixture image chạy qua Tesseract thật không đồng nghĩa provider fixture; ghi mode
và prediction_source quan sát thực tế. Screenshot nằm trong test-results, không commit DB,
model weights hoặc logs cá nhân.

## Gate còn mở

Candidate/freeze receipt #81–#83, stability #84, quality target và owner sign-off theo #76
phải được đối chiếu lại lúc nghiệm thu cuối. Kết quả trên main hiện hành chỉ là baseline
regression. Nếu có defect mới, dedupe rồi ghi issue riêng khi ngoài acceptance; không giảm
assertion hoặc mở rộng scope ngầm.
