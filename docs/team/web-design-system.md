# Theme web và cách tiếp tục phát triển

Theme thuộc một frontend hiện hành, không tạo app/engine/API khác. Kế hoạch owner giao ở
[#144](https://github.com/teamfuturetime/document-inteligence/issues/144), các đầu ra #145–#156.
Trí (`congtri2103`) là reviewer theo yêu cầu owner; request review không có nghĩa đã approve.

## Thành phần và phạm vi

`frontend/src/app/theme/index.css` là điểm nhập; `styles.css` chỉ nhập theme, không giữ CSS cũ
song song. Tokens đặt trong `tokens.css`: nền slate sáng, surface trắng, chữ slate đậm, accent
blue; trạng thái dùng success/warning/danger kèm chữ, không chỉ màu. System font không tải
font bên ngoài. Controls tối thiểu 44px, focus nhìn thấy, reduced-motion và forced-colors.

`components/` chứa Button, TextInput/SelectControl, StatusPill, Panel, Toolbar, Icon,
AppNavigation, BackendStatus, SelectedFile và PredictionValue. Theme theo feature đặt tại
session/upload/documents/preview/review/history CSS; layout/responsive dùng chung.
Desktop sidebar; mobile dùng native dialog, Escape và trả focus. Khi guard từ chối chuyển
trang, drawer giữ mở và giải thích; không bỏ qua draft chưa lưu.

Feature workflow vẫn sở hữu callbacks và state. Không thêm fetch/retry/auth vào primitive.
Dùng `??` cho giá trị có thể là 0; `is_reviewed=true` cùng null là xóa chủ động. Không dùng
prediction ghi đè review, không tự tạo JSON export từ form. Preview ảnh/SVG dùng cùng
coordinate frame; thay padding ngoài frame, không dịch riêng overlay. Chạy browser geometry
100/150/200% khi đổi preview hoặc zoom.

## Phối hợp với web và Android

Thảo tiếp tục phần export #130–#141 theo phân công hiện hành; redesign không thêm renderer,
endpoint hoặc hứa có XLSX/DOCX/PNG/PPTX. Khi hai nhánh cùng sửa DocumentWorkspace/ReviewPanel,
đọc callbacks của cả hai và tích hợp trên main đã cập nhật, không ghi đè bằng bản theme.
Android dùng backend/contracts chung theo ADR0012, không nhập CSS hoặc tạo OCR riêng.

Các PR theme xếp chuỗi theo bảng trong issue #144: mỗi PR chỉ delta của issue, base là PR trước. Reviewer đọc
đúng base/head. Chỉ tích hợp theo dependency: PR trước vào main, PR sau retarget main và chạy
CI đúng head mới; không merge một PR sau vào nhánh feature rồi coi là đã vào main. Không
xóa nhánh lịch sử. Merge cần review thật, Product checks success và quyền owner.

## Chạy và kiểm tra

Lệnh setup/dev/E2E chuẩn vẫn là README gốc và scripts/dev.py. Không dùng cấu hình runtime tạm
trong báo cáo làm cấu hình CI mới. Bộ frontend: contracts:check, typecheck, lint, format:check,
test, build. Browser chính có native invoice PNG/JPEG/PDF và application; auth native riêng;
keyboard/readiness/error/autosave dùng doubles có nhãn rõ. Theme test kiểm sáu chiều rộng,
filechooser thật, skip link, Escape/focus và reduced motion; không chứng minh chất lượng AI.

Trang Giới thiệu dùng hóa đơn giả lập `frontend/public/samples/invoice-may-mart.webp`. Nguồn và SHA-256 nằm trong `invoice-may-mart.provenance.json` cạnh ảnh.
DB/uploads/models, browser traces, screenshots và `.taste-skill/` ở local/ignored. Không đưa
thông tin người dùng thật vào ảnh review. Xem [kết quả nghiệm thu theme](../testing/web-theme-verification.md).
