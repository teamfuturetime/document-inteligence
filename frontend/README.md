# Frontend

[Demo web](../docs/demo/README.md) minh họa Local/Server, sửa ô v2 và xuất báo cáo. Dùng [runbook năm định dạng](../docs/product/export-runbook.md) cho thao tác hiện hành. Các mốc từng renderer dưới đây ghi phạm vi triển khai theo issue.

[Word export workflow and guards](../docs/product/web-docx-export.md) — EX-07 #135;
JSON remains default, Word downloads an editable report from confirmed server data.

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

## Export control và download helper — EX-03

[#131](https://github.com/teamfuturetime/document-inteligence/issues/131) tách luồng tải
file theo [ADR0013](../docs/decisions/0013-confirmed-document-export-formats.md).
Control **Định dạng xuất** mặc định JSON; #133 thêm **Excel (XLSX)** theo
[hướng dẫn sử dụng](../docs/product/web-xlsx-export.md). JSON giữ `/export`, XLSX
dùng `/export/xlsx` qua cùng helper; không dựng workbook trên frontend. Nút tải bị khóa
khi chưa confirmed/latest/succeeded, có validation issues, còn dirty/saving, backend
chưa sẵn sàng hoặc đang có thao tác. Khóa đồng bộ ngăn hai kích hoạt trong cùng lượt.
Lỗi xuất có alert riêng, code/request ID khi API cung cấp, và nút thử xuất lại thủ công.
Sau tải, focus trở lại nút khởi tạo nếu người dùng chưa chuyển sang nơi khác.

- `api.downloadExport` lấy document/run/revision đang xem làm query; không gửi dữ liệu
  form để dựng file. `exportFormats.ts` chỉ liệt kê định dạng đã triển khai, có kiểm tra
  runtime. Muốn bật thêm định dạng phải có backend renderer/endpoint, bổ sung mapping
  URL trong adapter và tests tương ứng; không chỉ thêm tên vào danh sách lựa chọn.
- `download.ts` đọc response thành Blob sau `response.ok`; không parse file thành JSON
  hoặc dựng lại bytes từ local fields. Lỗi dùng parser `apiError.ts`, giữ APIError và
  fallback text nếu proxy/body không đúng envelope.
- Filename canonical `document-{id}-r{revision}.{format}` dùng ID/revision/format đã kiểm.
  Không cho `Content-Disposition` hoặc filename upload thay ID/revision/extension,
  kể cả header có path, duplicate parameters hoặc filename mở rộng. Đây là chủ ý bỏ
  qua tên không đáng tin, không phải parser RFC5987 cho tên tùy ý.
- Helper giữ session revision/request epoch từ đầu request, subscribe trong thời gian
  tải và abort khi identity/epoch thay đổi hoặc phiên uncertain. Guard vẫn kiểm sau
  khi đọc Blob để chặn response muộn dù transport không tuân abort. ReviewPanel hủy
  request khi unmount hoặc mất kết nối; logout/401/đổi phiên không replay request cũ.
  Reconnect không tự tải lại, người dùng phải kích hoạt mới.
- Với HTTP401 đã được `sessionFetch` xác minh thuộc phiên hiện hành, session hết hạn
  được publish ngay khi nhận headers. Download chỉ bỏ qua đúng notification này để
  đọc xong error envelope đang streaming, giữ code/request ID khi body hợp lệ;
  không đọc response lỗi thành Blob. Abort từ caller/unmount hoặc một thay đổi
  session tiếp theo vẫn hủy body và thắng error cũ. Response401 của phiên cũ không
  được expire phiên mới; không trì hoãn logout để đợi body hoặc tự replay request.
- Anchor tạm luôn bị gỡ; object URL được revoke sau 1 giây, cả khi click lỗi hoặc
  component đã unmount sau tải. Trước khi Blob hoàn tất/guard đạt thì chưa tạo URL.
  Thông báo gửi file đến trình duyệt không khẳng định người dùng đã lưu file.

Regression ở `apiError.test.ts`, `download.test.ts`, `download.session.test.ts`,
`ReviewPanel.export.test.tsx` và `ReviewPanel.test.tsx`. Browser keyboard dùng HTTP
doubles để kiểm Tab/Space/Enter, JSON/Excel selector, error/manual retry, filename,
download bytes và focus ở desktop/mobile. Native invoice/application/session tests
tiếp tục kiểm JSON export thật. Không dùng doubles làm evidence OCR hoặc thay final
acceptance #85/#140; kết quả chạy và CI đúng HEAD nằm trên PR của #131.

P3 streaming401 có regression `ReadableStream` gắn request AbortSignal trong
`download.session.test.ts`, gồm abort/logout/đổi owner/revalidate/reconnect khi body
còn mở. `e2e/download-stream.spec.ts` dùng server HTTP synthetic cùng origin, flush
headers401 rồi giữ body chưa hoàn tất; Chromium dùng Fetch thật để kiểm anonymous
được publish trước khi trả body, giữ `AUTH_REQUIRED`/`request_id`, không download
hoặc replay. Server này không là evidence auth backend/native OCR.
