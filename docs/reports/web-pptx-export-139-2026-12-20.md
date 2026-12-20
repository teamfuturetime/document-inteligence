# EX-11 / #139 — PowerPoint web download và package readback

PR [#260](https://github.com/teamfuturetime/document-inteligence/pull/260), parent128,
dependency131 CLOSED. Owner cho phép bắt đầu khi backend138/PR252 còn OPEN.
Worktree `.worktrees/issue-139`, branch `feat/139-export-pptx-web` tạo từ HEAD252
`3b7e281010810a1a519525f31aa998c2d403307d`; main khi fetch
`6afe18801b4b327632efd4c54a38fcb4cda908f2` đã có PNG web.
PR target `feat/138-export-pptx` để diff chỉ139; giữ nguyên worktrees/evidence cũ.

Implementation `de3fdc65c6e476debd491fab6df661d4a12c5d6c`; keyboard inventory
regression correction `0b8dbc7ca71feffd82efe491534073e7f027e2c2`. Bộ capture cuối
dưới đây chạy trên **clean0b8dbc7, source_dirty=false trong cả sáu packets**.
Commit evidence tiếp theo chỉ đổi báo cáo này; final HEAD/base/CI ghi trên PR.

## Hành vi và validation

PowerPoint dùng shared authenticated Blob download/guards/session/dirty/row locks,
duplicate lock, manual retry/diagnostics, URL cleanup và focus. JSON vẫn mặc định;
chọn format không request. Guidance rõ báo cáo chỉnh sửa được cho tài liệu đang chọn,
chưa dashboard nhiều tài liệu hoặc phục dựng ảnh nguồn. Không renderer frontend,
backend/contracts/generated changes hoặc API/DB version mới.

- Frontend contracts/typecheck/lint/format/build và **336 tests/21files PASS**.
  Sau keyboard-only correction, static gates chạy lại PASS; component source giữ nguyên.
- Full browser cuối **28/28 PASS** trên clean0b8dbc7; synthetic Google transport
  **2/2 PASS** cùng source. JSON/XLSX/DOCX/PNG vẫn download/readback, PNG overflow
  và explicit Word action vẫn được kiểm cùng application long case.
- API/Blob matrices: raw bytes/route/query/filename, HTTP401/403/404/409/422/500,
  network, abort/logout/switch/verify/reconnect, không replay/retry/fallback.
  Component: save/confirm/export busy, draft/dirty/invalid/old-run/offline,
  v2 row edit/add/delete/restore locks, same-turn duplicate, diagnostics và focus.
- Ruff193/contracts29/data6+150/evaluator6/frozen30 PASS; repository216 Markdown
  PASS trước evidence update, được kiểm lại trước commit. Native Tesseract workflow
  riêng **20 local +26 session checks PASS**.
- Full backend local **1146PASS/3FAIL/7SKIP**, không green: ba lỗi WinError1314 tạo
  symlink trong android acceptance/storage portability; bảy skip symlink trong
  backup/doctor. Không đổi tests hoặc gọi skip thành pass. Backend tree/lock không
  thay trong139; full Linux suite ở Product CI là gate riêng.

Các lượt chưa đạt được giữ log: focused browser đầu6PASS/1FAIL vì sentinel làm input
vượt16000 ký tự; sửa test input15980W + ` KẾT_THÚC_139` trong domain. Full browser
đầu24PASS/4FAIL vì keyboard assertion còn bốn options; cập nhật inventory năm formats
theo requirement, focused keyboard4PASS, rồi chạy lại đủ28PASS. Không che product bug
bằng đổi expected. Lượt frontend sau thêm busy test có unused mock parameter; sửa
typing của test và toàn bộ gates336PASS. Pre-commit captures không phải bộ clean cuối.

## UI downloads thật và readback

Chromium/Playwright1.64.1, Node24.16.0/npm11.13.0, Python3.14.5, python-pptx1.0.2,
backend0.11.0, native Tesseract5.5.0.20241111 với pinned vie/eng models. Commands từ
worktree root, toolchain pins trên PATH và `PYTHONUTF8=1`:

```text
python scripts/dev.py frontend-check
npm --prefix frontend run test:e2e -- --output ../runtime/verification/pptx-web-139/native-verified
npm --prefix frontend run test:gemini -- --output ../runtime/verification/pptx-web-139/gemini-verified
uv run --project backend --locked python scripts/verify_product.py --output runtime/verification/pptx-web-139/native-local.json
uv run --project backend --locked python scripts/verify_product.py --auth-mode session --output runtime/verification/pptx-web-139/native-session.json
```

Trên Windows dùng `npm.cmd`. Browser helper `frontend/e2e/pptx-download.ts` gọi
`uv run --project backend --locked python -c ...` để đọc chính file UI vừa lưu;
không render lần hai hoặc dựng bytes ở frontend. HTTP200/MIME/attachment/no-store/
nosniff/request ID/canonical filename/persisted query và đúng một receipt PPTX mỗi
revision đều được kiểm. SHA256 được tính lại khi lập inventory sáu packets.

Readback toàn bộ ordered metadata9/fields5,7,21/items8fields, 16:9 EMU,
null/zero/Unicode/leading-zero IDs/exact decimal và duplicate codes/order. Long field
58slides giữ toàn bộ value/sentinel khi nối continuation fragments, chỉ bỏ a:br
layout, không trim/normalize. ZIP hợp lệ, text/tables editable, không source media
hoặc embedded fonts. Tổng **sáu UI files/74slides readback**, không phải74slides visual.

Invoice/application inference dùng Tesseract thật trên permitted synthetic images,
sau đó scripted review. V2 dùng synthetic Google transport rõ ràng, không Google live
hoặc benchmark OCR. JSON/PPTX là hai export requests: business data/identity/provenance
exact; timestamp PPTX được kiểm từ thời điểm JSON export đến khi tải xong, không
đòi hai request có cùng timestamp. Receipt không bảo đảm người
dùng đã lưu file. Raw packets/JSON/PPTX/screenshots/logs/inventory giữ ngoài Git tại
`runtime/verification/pptx-web-139/{native-verified,gemini-verified}` và `inventory.json`.

## Visual và gates còn lại

Agent xem hai browser controls screenshots desktop1280/light và mobile390/dark:
wrapping rõ, focus ring nhìn thấy, không tràn ngang; browser đo scrollWidth của
controls. Đây là HTTP-double UI evidence, không slide render.

**Không fresh render/visual các slide UI139.** Chỉ kế thừa
[#138 clean214570b,33slides LibreOffice24.2.7.2/Noto Sans2.008](pptx-export-138-2026-12-20.md).
Renderer không đổi trong139 nhưng source/files138 khác packet139; không nhận33slides
đó là execution mới. PPTX chỉ đặt typeface, không embedded font. Microsoft PowerPoint,
Google live và independent human visual QA NOT RUN trong lượt139.

Workflow Product CI chỉ auto PR vào main; workflow_dispatch đúng final task HEAD
là CI stacked tạm thời với base252 được ghi riêng. Không thay workflow/filter để
né gate. Sau252 merge cần đồng bộ/retarget main, kiểm diff và Product CI mới đúng
final HEAD/base. Trí/congtri2103 và Tùng/canhtungdz tự review; không request Quang
hoặc xác nhận thay họ. Chưa đề xuất merge, không đóng139 hoặc bắt đầu140/141.

## Inventory của clean UI capture

| Sample | Document ID | Run ID | Revision | Slides |
| --- | --- | --- | --- | --- |
| application-short | `b0222b5c80a54b809802682d4626c15f` | `0e77285e668149f2a31e39a0d3cd708b` | 3 | 2 |
| application-long | `b0222b5c80a54b809802682d4626c15f` | `0e77285e668149f2a31e39a0d3cd708b` | 4 | 58 |
| invoice-jpeg | `9b5cc77a38514531ba8afb9253225409` | `3a2fcffc14a949dd9e54fbb801df9f6c` | 3 | 2 |
| invoice-pdf | `b3ad06f0021d4fc89163772d4b5f1c5b` | `367918cd710c478aa5625cf7d373bcaf` | 3 | 2 |
| invoice-png | `c1aec77573794fe1b95811c81d8b1a22` | `6b3caaaf77f342f98e529e2e2154f70d` | 3 | 2 |
| invoice-v2 | `d97875b1423b4ffab635c6a280ec66a9` | `9bb4f9aa71594550b57e0e2473cf4919` | 2 | 8 |

| Sample | PPTX SHA256 |
| --- | --- |
| application-short | `aa1b32da2b8fb4f87111b871fc5981a6594b1dc11bd5f18c8472cf801687cb98` |
| application-long | `635fd26f3daf76b637fa59ecdc1d83f6721b2a35b3c4b712ec2ba3c8c7ad1461` |
| invoice-jpeg | `4780194b805ba2f357378b5748152aa9093f149f20f49bfac56ef4680529dd4e` |
| invoice-pdf | `d0a675e9595adfb43c4df1458f47121a8403b84a1ba8b23dcb69bb3cde0ad287` |
| invoice-png | `2d347a3466118efe33935f668bcbfdd1cef13e9abaf035a678e73b84d59769f2` |
| invoice-v2 | `61ddf9dd5af3958915b432ac6cc7a7bd09f8c494d0d9d8b12472c6727917c072` |
