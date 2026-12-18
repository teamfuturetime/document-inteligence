# Tiến độ và điều hướng đối chiếu trên Android · #190

Baseline triển khai: `a5be0cafc1e1edb64590fa6f51ad8d568a11ada5`, sau khi tích hợp Light/Dark/System của #187.

| Tiêu chí | Điểm tích hợp | Cách kiểm |
| --- | --- | --- |
| Tiến độ local rồi persisted, null/empty/0 vẫn là quyết định review | Projection từ `ReviewUiState` theo thứ tự schema | JVM và Compose trước/sau edit, Save, reload |
| Số trường lỗi duy nhất | Các field ID từ validation của snapshot | Duplicate issues, trạng thái đủ review nhưng còn lỗi |
| Trước/tiếp/tới trường cần kiểm tra | Điều hướng form qua cơ chế cuộn và focus của Compose | Biên, trường lỗi đã review, hai loại tài liệu, không write |
| Access, layout và lifecycle | ReviewWorkspace gate, AppShell viewport, Material theme | IME, font 130%, landscape, recreation và đổi context |
| Giữ contract hiện có | ViewModel, validator, request và export hiện hữu | Regression save/null/CAS/confirm/JSON export |

Issue190 dùng các dependency đã tích hợp. Mỗi mốc được kiểm trước khi bàn giao: projection và test, thanh tiến độ, điều hướng, kiểm layout/lifecycle và nghiệm thu native.

## Hành vi trên form

- “Đã đối chiếu” đếm `isReviewed`. Quyết định local thay thế persisted cho cùng field, kể cả khi local là khôi phục bản máy. Giá trị null, chuỗi rỗng và số 0 đều có thể nằm trong một quyết định đã đối chiếu.
- “Số trường có lỗi” đếm ID field từ kết quả validation trên snapshot đã tải. Nhiều lỗi của một trường chỉ tính một. Kết quả validation đổi khi backend trả snapshot mới. Tiến độ và số lỗi độc lập với điều kiện Save, Confirm và Export.
- Trước/tiếp đi theo thứ tự trong form và dừng ở hai đầu. “Tới trường cần kiểm tra” chọn trường chưa đối chiếu hoặc có lỗi. Từ một trường, nút tìm tiếp theo thứ tự form rồi vòng về đầu và bỏ qua chính trường hiện tại. Trường đã đối chiếu nhưng có lỗi vẫn có thể là đích.
- Điều hướng cuộn và focus editor. Khi editor bị khóa, điều hướng focus tiêu đề trường. Các thao tác này không gửi request ghi. Focus request nằm trong UI của context hiện hành và được bỏ khi đổi owner, backend, document hoặc run. Draft vẫn thuộc ViewModel hiện hành và được giữ qua recreation theo policy cũ.

## Chạy focused tests

Từ `android/`:

```sh
./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest
```

Windows dùng `gradlew.bat`. Dùng emulator riêng theo [runbook review/export](../../android/docs/review-export-testing.md). Kiểm đúng API runtime và thiết lập font trước khi chạy. Dùng `review.ReviewProgressNavigationTest` và `review.ReviewPanelTest` cho Compose với controlled gateway. `acceptance.NativeReviewProgressTest` cần loopback synthetic session fixture trên port 18098 và Tesseract vie/eng, như runbook. Test chọn ảnh qua controllable ContentProvider và thực hiện upload từ UI tới backend thật. Các case `review.NativeReviewUiTest`, `acceptance.NativeReviewExportTest` và `acceptance.PostIntegrationUiSmokeTest` kiểm hồi quy lưu, explicit null, CAS, confirm, và lưu JSON bằng provider/system UI tương ứng.

Chạy native với `-e expected_api 24` hoặc `36` khớp AVD và `-e expected_font_scale 1.3` khi chạy font 130%. Test ghi orientation, IME và revision trong cache evidence. Trước khi kết thúc, so sánh font scale, accelerometer_rotation và user_rotation với thiết lập ban đầu. Nếu API24 tự materialize giá trị mặc định font không có key, chờ cấu hình mặc định ổn định rồi xóa riêng raw override và đọc lại để xác minh.

## Accessibility và bước đối chiếu bổ sung

- Tab/focus theo thứ tự form. Tên truy cập của nút điều hướng đọc cả hướng và tên trường đích. Headings dùng state description để phân biệt đã đối chiếu và có lỗi.
- Chi tiết validation xuất hiện cạnh editor tương ứng. Báo lỗi không gắn với field trong schema vẫn xuất hiện dưới form. Bộ đếm không tạo trường giả từ những lỗi đó.
- Trong reload hoặc conflict, editor bị khóa. Điều hướng có thể tới heading để đọc nội dung hiện có. Khi mất quyền xác minh, cả form và điều hướng đều ẩn cho đến lượt đọc hợp lệ.
- Chạy các regression Compose về target, error details, pending reload, null, empty, discard, wrap, paused access và confirmed export gate. Trong walkthrough native, đổi theme khi draft đang tồn tại rồi đổi lại, kiểm vùng Save khi IME vẫn hiện, và so history trước/sau thao tác Save duy nhất.
