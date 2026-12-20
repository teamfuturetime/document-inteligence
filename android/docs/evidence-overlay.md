# Kế hoạch evidence overlay (#189)

Baseline 84b27556. #185 cung cấp PNG và evidence đã xác thực trong source frame. #188 sở hữu viewport, transform và gesture. ReviewWorkspace là điểm nối theo owner, backend, document, run và input, còn ReviewPanel đã có cơ chế focus và cuộn đến field.

1. Lập chỉ mục span → fields từ SourceEvidence. Field đang chọn được ưu tiên khi span dùng chung, sau đó theo thứ tự definitions. Khi box chồng nhau, ưu tiên box nhỏ nhất rồi theo thứ tự span.
2. Hit test bằng phép biến đổi ngược của viewer. Chỉ nhận tap nằm trong box đã cung cấp. Renderer dùng cùng transform và giới hạn canvas.
3. Phân biệt tap đơn với drag theo touch slop và pinch theo số pointer. Giữ cuộn cha khi fit. Kết nối field focus và scroll qua cơ chế navigation hiện có.
4. Cung cấp toggle, phân biệt nét viền selected, control chọn trường không cần chạm ảnh và thông báo thiếu evidence. Selection chỉ là UI state theo context, nằm trong RAM.
5. Kiểm JVM cho mapping/geometry, Compose gesture và form navigation, native API24/API36 với dữ liệu synthetic và HTTP/auth/SQLite. Đối chiếu CI trên commit bàn giao.
