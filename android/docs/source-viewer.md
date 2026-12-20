# Trình xem ảnh nguồn Android (#188)

Mở một tài liệu đã xử lý thành công trong màn hình review. Mục **Ảnh nguồn từ máy chủ** hiển thị PNG chuẩn hóa của tài liệu qua session hiện tại. Preview của picker vẫn nằm ở khu vực chọn ảnh. Nếu đọc ảnh bị lỗi, viewer hiển thị nguyên nhân và cho thử GET lại khi binding còn hợp lệ.

- **Vừa khung** hiển thị toàn bộ ảnh ở 100%. Nhón hai ngón hoặc dùng **Phóng to** và **Thu nhỏ** để thay đổi trong khoảng 100–400% của mức vừa khung.
- Khi vừa khung, kéo một ngón tiếp tục cuộn trang review. Khi phóng to, có thể kéo ảnh theo trục có phần nội dung nằm ngoài khung. Tâm được giữ giữa khung trên trục mà toàn bộ ảnh đã vừa.
- Activity recreation giữ độ phóng và dịch chuyển tương đối trong RAM, áp lại biên theo kích thước mới. Owner, backend, document, run hoặc input đổi sẽ bắt đầu lại ở Vừa khung.

`SourceTransform` ánh xạ hai chiều giữa source frame và viewport, dùng cùng transform để vẽ ảnh đã sample. Backend đã chuẩn hóa orientation. Source frame tiếp tục là cơ sở tọa độ cho #189.

`ReviewWorkspace` chỉ hiển thị viewer qua cổng review hiện có. `rememberSourceState` ở #185 vẫn quyết định khi nào ảnh được lấy và render, sở hữu bitmap và hủy đọc khi mất context hoặc không còn RESUMED. Viewer giữ thông số thu phóng trong RAM và chỉ gọi luồng đọc. Không có decoder, kho ảnh hoặc transport bổ sung.

## Kiểm thử

Chạy build, lint, JVM và compile instrumentation theo [Android README](../README.md). Dùng [fixture source](source-evidence.md#kiểm-tra-tái-lập) trên loopback và package instrumentation `vn.edu.docintel.android.source`. `SourceViewerComposeTest` có các ca gesture, nút, context, trạng thái đọc và fixture HTTP/auth/SQLite. Fixture dùng PNG synthetic đã seed.
