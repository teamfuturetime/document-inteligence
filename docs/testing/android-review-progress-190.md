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
