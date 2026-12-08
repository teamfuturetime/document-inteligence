# Frontend dependency remediation — #88

canhtungdz với Codex hỗ trợ; 08/12/2026 (Asia/Ho_Chi_Minh).
Base main `ae7a6627dbf4318691d04627aa8bf44aafe1b53c`; Node24.16.0/npm11.13.0,
macOS arm64. Lock-only update bằng npm, không sửa lock bằng tay hoặc audit fix/force.

## Snapshot và quyết định

Lock trước SHA256 `19647a05eeb0d93cad4b2ec6c0bac759335b83a5e22cc63401bbfc7b40f60501`:
audit full có 2 affected packages (critical1, low1), production0. cross-spawn7.0.6
qua eslint10.12.0 có ba advisory:

- [GHSA-ghv9-86vm-4v8m](https://github.com/advisories/GHSA-ghv9-86vm-4v8m): patched7.1.0.
- [GHSA-m6qr-m48x-3xhh](https://github.com/advisories/GHSA-m6qr-m48x-3xhh): patched7.1.0.
- [GHSA-w3gc-668g-rf8f](https://github.com/advisories/GHSA-w3gc-668g-rf8f): patched7.1.1.

Vì vậy không dùng đề xuất7.1.0 cũ như bản vá đầy đủ. `npm --prefix frontend update
cross-spawn --package-lock-only --ignore-scripts --no-audit --no-fund` chọn7.1.2 trong
range ^7.0.6 hiện có. Diff chỉ version/resolved/integrity của package này; manifest,
override minimatch, schema và app version giữ nguyên.

Exposure theo primary advisory là Windows subprocess với input không tin cậy.
cross-spawn nằm dev tooling, ESLint CLI dùng spawn cho config inspector; không có import
trong frontend/src. Chưa xác định đường từ upload/OCR/review tới arguments này;
không suy thành an toàn toàn diện hoặc xác nhận exploit sản phẩm.

Lock sau SHA256 `68485689decb7a5d208a3506cfc2a8bf8ec1eadff3067d5208611bd58cf63521`.
Snapshot metadata-only UTC `2026-12-07T21:28:39.644556+00:00`, registry
https://registry.npmjs.org, môi trường chỉ PATH/TMPDIR và npm configs/cache tạm riêng:

| Audit | Exit | Affected packages |
|---|---|---|
| full | 1 | low1, high0, critical0 |
| omit-dev | 0 | 0 |

Môi trường tối thiểu này không phải filesystem sandbox cô lập toàn máy. Không chạy
dependency scripts trong audit. Một snapshot trước đó cùng lock với npm config kế thừa
báo9 affected packages low qua dependency propagation; không gộp package count thành
advisory count hoặc sửa lại snapshot. Finding còn lại là minimatch11.0.8,
[GHSA-3924-r96c-gp9w](https://github.com/advisories/GHSA-3924-r96c-gp9w), theo dõi riêng
tại [#116](https://github.com/teamfuturetime/document-inteligence/issues/116).

## Kiểm chứng

- npm ci --ignore-scripts --no-audit --no-fund: PASS trên lock mới.
- python3 scripts/dev.py frontend-check: PASS contracts/typecheck/lint/format,
  104 unit tests và build.
- playwright.keyboard.config.ts: PASS2/2 Chromium,1280/390px; HTTP doubles.
- Product checks Windows/Linux đúng PR head, review của tuanqtb123-creator và
  integration còn pending; không tự merge/đóng issue. Audit0 production không phải
  security audit toàn diện. Không chạy exploit payload.
