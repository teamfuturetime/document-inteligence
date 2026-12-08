# Web local baseline regression — #85

canhtungdz với Codex hỗ trợ; ngày08/12/2026 (Asia/Ho_Chi_Minh). **Final web-local gate:
Blocked** bởi candidate #81–#83 và stability #84. Đây là nghiệm thu regression trên nền
hiện hành, không phải frozen candidate, benchmark accuracy hoặc owner/human sign-off.

## Source và môi trường

Base main `ae7a6627dbf4318691d04627aa8bf44aafe1b53c`; coverage JPEG/geometry
`b780f59`, application `a9c3d85`; packet `492b088`.
PR #117/#118/#119 chưa tích hợp vào source này: kết quả của chúng được ghi riêng,
không ghép thành một integrated SHA. UI/app0.6.0, SQLite2, export1.0.0.

macOS arm64/CPU; Node24.16.0/npm11.13.0; Python3.14.5; Playwright1.64.1,
Chromium156.0.8078.4; Tesseract5.5.2, Pillow12.3.0, Pydantic2.13.5.
Runtime helpers là thư mục tạm synthetic, không sử dụng DB người dùng.
DOCINTEL_TESSDATA_DIR trỏ models đã có; không tải model mới hoặc fallback fixture.

Native reports ghi source `b780f591ea3ca35d3305f5dda1d32a29b283e44a`, git_dirty=true:
lúc bắt đầu run, application browser test còn untracked; backend/pipeline không sửa.
Không đổi thông tin này thành clean candidate. Source pipeline SHA256
`e1c5c460d1bd6f5bc4564565ce031797e85f4a4ea2b6f69fe187b6a84f67bf48`;
config inference-config-1.1.0, PSM6/rotation0/scale1/autocontrastfalse,
hash `3615bd047d1f1e3897482040368f991002d12cfc9bc2e8a9591e871308d1b5ff`.
Rules label-rules-1.0.0/hash `10e7c040a535cbdbeac240f68a24d0f7149041619d131ec190e6a2d5937eebcd`;
confidence evidence-minimum-ocr-abstain-1.1.0, chưa calibrated.

Models revision `87416418657359cb625c412a48b6e1d6d41c29bd`, SHA256:
vie `79df64caf7bcfb2a27df5042ecb6121e196eada34da774956995747636d5bfa1`;
eng `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2`.

## Sample và quan sát trực tiếp

- hoa_don_007.png: SHA256 `e3aedcd764f7466491623de17437031ecc532a67e0fea2f009a30fadd7898969`.
- hoa_don_007.pdf: SHA256 `36639ed1d790f7b0af76ab846c147289912b60498ef2a1e7e09a89c3abddf43a`.
- fixture_001.png: SHA256 `24ba90c5dda99ac26be951a1ec8d949af552e0d1ef5d60dbe2dfc9087b60c800`.
- JPEG là derivative in-memory từ PNG trên qua Chromium canvas quality0.95, không
  thêm vào dataset/split hoặc dùng làm benchmark. Backend nhận bytes JPEG thật.

Codex đã xem ảnh fixture_001 gốc để đối chiếu các giá trị scripted review; inference
chỉ nhận ảnh, không nhận annotations/gold. Codex cũng xem screenshots preview PDF1280px,
JPEG390px và application390px: highlight nằm trên nhãn/giá trị tương ứng, không tràn
viewport trong các ảnh này. Đây là kiểm bằng công cụ/agent, **không phải human review**.
Geometry automation kiểm cả PNG/JPEG/PDF/application ở1280/390px × zoom100/150/200%.
Không tuyên bố đã xem trực tiếp mọi field/mọi zoom hoặc chứng minh rotation chưa chạy.

Screenshots/trace là artifact ignored trong frontend/test-results. Helper dùng SVG
getBBox + getScreenCTM để so geometry với ảnh, bỏ stroke trang trí khỏi phép đo.
Lần harness đầu dùng boundingBox gồm stroke đã fail; đã sửa phép đo, không nới dung sai
hoặc sửa product mapping. Application harness ban đầu gặp response body bị DevTools
thu hồi; chuyển kiểm persisted state qua HTTP list/detail, giữ assertions202/null/export.

## Kết quả thực chạy

| Lệnh / ca | Kết quả | Giới hạn |
|---|---|---|
| python3 scripts/dev.py frontend-check | Pass: contracts/typecheck/lint/format,104tests,build | Source a9c3d85 |
| python3 scripts/dev.py e2e | Pass11/11 | 4 native workflows +7 HTTP doubles, không gọi tất cả là native |
| playwright.auth.config.ts | Pass8/8 | SQLite/Tesseract native, transport holds có chủ đích; source hiện hành chưa có #113 |
| playwright.autosave.config.ts | Pass11/11 | Inference doubles, không là native OCR |
| verify_product.py --output runtime/verification/web-85-local.json | Pass20 checks | Native local, source/dirty state như trên |
| verify_product.py --auth-mode session --output runtime/verification/web-85-session.json | Pass26 checks | Native session; notification failure được inject có chủ đích |
| generate_contracts.py --check | Pass29 | Không đổi schema/generated files |
| check_data.py | Pass6 fixtures/150product samples | Layout templates được chia sẻ giữa splits; không unseen-layout claim |
| evaluate_fixtures.py --output runtime/verification/web-85-fixtures.json | Pass6 | Contract/evaluator fixture check, không model benchmark |

Native local report SHA256 `0fccc9e0f357f28b19bd1dded3560f09f64a74fe4698f2bd23e8ab82e057b665`;
session report SHA256 `fe48adcdb24adbbaf9f111488124f3d3ed594003584065b5c7c45a437ab33b97`.
Raw runtime/DB/uploads/models không được commit. Các lượt uv đầu bị sandbox chặn cache
trước khi checker bắt đầu; các kết quả Pass là lượt chạy lại thành công, không là skipped.

## Matrix bàn giao

O1/P1/R1/C1/X1: Pass baseline PNG/JPEG/PDF và application7fields; null giữ sau reload,
ID số0 đầu giữ string, export bằng revision persisted và prediction immutable.
R2/A1/A2/S1/O2: baseline browser/native đã kiểm409/lateACK/reconnect/owner/cancellation
theo các suites ở trên. N1/H1: native có notification-failure/restart/history checks.
B1/B2 và stability tổng thể: Blocked tới packet #84 cùng candidate.

Final visual review/candidate freeze/quality decision, integration của các PR frontend
và Product checks đúng integrated head: Pending/Blocked. Reviewer theo yêu cầu owner:
tuanqtb123-creator, chưa có independent review. Không chạy test holdout, tune AI,
đổi expected tests để che bug, tự merge hoặc chuyển phase API.

## Follow-up review — zoom thực tế

Theo góp ý P3 của review PR120, helper đã lấy kích thước raster ở100% làm baseline
riêng cho từng viewport, rồi assert width/height ở150/200% bằng baseline × zoom,
ngoài các assertions alignment đã có. Native invoice PNG/JPEG/PDF và application:
4/4PASS trên bản bổ sung; typecheck PASS.

Fault injection tạm cho canvas luôn giữ100% trong SourcePreview làm native PNG case
FAIL tại assertion kích thước zoom. Đã khôi phục nguyên bytes production sau kiểm;
không commit mutation hoặc sửa production. Đây là kiểm độ nhạy oracle, không là
defect zoom của sản phẩm. Chủ repo đã yêu cầu tích hợp các PR; phạm vi PR120 là
coverage/packet chuẩn bị, final candidate #85 vẫn Pending/Blocked sau tích hợp.
