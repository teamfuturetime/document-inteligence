# Tải Excel từ bản đã xác nhận

Mở tài liệu, đối chiếu kết quả, lưu các chỉnh sửa rồi chọn **Xác nhận bản lưu**.
Trong nhóm **Xuất tệp**, **Định dạng xuất** mặc định là **JSON**. Chọn **Excel (XLSX)**
và bấm **Xuất Excel (XLSX) đã xác nhận** để tải workbook của bản vừa xác nhận.
Chọn lại JSON và bấm **Xuất JSON đã xác nhận** khi cần bản JSON.

Excel hỗ trợ hóa đơn Local, hóa đơn có bảng hàng và đơn đề nghị. File có tên
`document-{id}-r{revision}.xlsx`. Hóa đơn v1 và đơn đề nghị có sheet `Du lieu`,
`Thong tin`; hóa đơn v2 có thêm `Hang hoa`, giữ đầy đủ header và từng dòng đã lưu.
Mã có số 0 đầu, số lượng thập phân, giá trị null và số 0 giữ đúng nghĩa.
Số tiền quá 15 chữ số có thể được Excel hiển thị gần đúng: dùng giá trị exact trong
`Thong tin` hoặc tải JSON để lấy chuỗi tiền nguyên vẹn. Không dùng số đã làm tròn
để đối chiếu số tiền chính xác.

Nút tải bị khóa khi đang xử lý/lưu/tải, có chỉnh sửa chưa lưu, bản chưa xác nhận,
đang xem lần xử lý cũ, dữ liệu chưa hợp lệ hoặc kết nối chưa sẵn sàng. Khi đang
tải, không sửa, thêm, xóa hay khôi phục dòng hàng. Hãy chờ thao tác kết thúc;
thông báo đã gửi file đến trình duyệt không xác nhận file đã được lưu trên máy.

## Khi Excel không tải được

- **EXPORT_TOO_LARGE (422):** một ô vượt giới hạn Excel. Chọn **JSON** trong
  **Định dạng xuất**, rồi bấm **Xuất JSON đã xác nhận** để lấy toàn bộ dữ liệu.
  Ứng dụng không cắt dữ liệu, không tự chuyển format và không tự tải JSON.
- **Xung đột bản lưu/lần xử lý (409):** tải/đối chiếu bản mới, kiểm dữ liệu đã lưu
  và xác nhận trước khi thử lại. Không xuất từ nội dung chưa lưu trên form.
- **Phiên đăng nhập hoặc quyền truy cập (401/403/404):** kiểm tài khoản, đăng nhập
  lại khi cần và mở lại tài liệu được phép truy cập. Thao tác tải cũ không tự chạy lại.
- **Lỗi server hoặc mất kết nối:** giữ mã lỗi và request ID để báo hỗ trợ. Chờ kết
  nối được kiểm tra, rồi chủ động bấm thử lại. Thay đổi format chỉ chọn format;
  chỉ nút tải mới tạo yêu cầu tiếp theo.

Keyboard: Tab đến selector, chọn JSON/Excel bằng phím điều hướng, Tab đến nút và
dùng Space/Enter để tải. Khi tải xong, focus trở lại nút nếu bạn chưa chuyển sang
vị trí khác. Luồng này dùng được trên desktop/mobile và theme sáng/tối.
