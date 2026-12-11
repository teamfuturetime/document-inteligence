# Frontend

React/TypeScript/Vite. `src/app` là shell/navigation; `src/features/documents` là workflow sản phẩm; FixtureViewer giữ catalogue minh họa riêng. `src/lib/api.generated.ts` sinh từ backend OpenAPI, không sửa tay. Feature API client xử lý error codes và server export; form không tạo JSON cuối từ local state.

Cài và chạy theo [README gốc](../README.md) / scripts/dev.py; không duy trì một chuỗi setup riêng ở đây. Vite proxy `/api` về backend localhost:8000; đổi `API_PROXY_TARGET` nếu dùng cổng riêng. CORS origins backend phải khớp origin thực.

Các scripts contracts:check/typecheck/lint/format:check/test/build phải đạt. ReviewPanel tests kiểm explicit null, conflict và archived read-only; browser native workflow ở `e2e/invoice.spec.ts`, chạy bằng `python scripts/dev.py e2e`. Kết quả mới ở [consolidation verification](../docs/consolidation-verification.md); [báo cáo24/10](../docs/reports/product-verification-2026-10-24.md) là evidence lịch sử.

Nghiệm thu web theo [packet #85](../docs/testing/web-local-acceptance-85.md).
Browser chính bao gồm PNG/JPEG/PDF hóa đơn và đơn đề nghị native;
`source-geometry.ts` kiểm preview ở1280/390px và zoom100/150/200%, lưu screenshots
vào test-results cho reviewer. JPEG được tạo trong bộ nhớ từ PNG synthetic hiện có;
scripted review/export không phải benchmark prediction. Các config auth/autosave,
readiness/errors/keyboard chạy riêng, tuần tự theo README root và acceptance matrix.

Theme và quy ước component: [web design system](../docs/team/web-design-system.md).
Kết quả redesign: [web theme verification](../docs/testing/web-theme-verification.md).
