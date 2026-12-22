# ADR0012 — Android client phát triển song song

> Cập nhật tại `394096c2` · [Android](../../android/README.md) đã có build, CI và luồng JSON dùng chung backend. Nội dung gốc bên dưới ghi bối cảnh lúc đề xuất.

Ngày04/12/2026; owner trực tiếp yêu cầu thêm android/ và giao Trí/Tuấn. Quyết định phạm vi
đã được owner giao; PR tài liệu còn cần review/tích hợp, không suy đồng thuận các thành viên.

## Quyết định

Mở Android client song song web/backend trong cùng repo. Một backend/domain/pipeline và
contracts dùng chung; Android không OCR on-device, không thêm vendor/cloud/payment.
Kotlin + Jetpack Compose là hướng bootstrap, pins/công cụ được chọn và kiểm chứng ở #95.
Nguồn: main42fc274, API0.6.0/schema2/export1.0.0; không tự đổi version API qua tài liệu.

Điều này thay gate cũ trong #76 vốn chỉ cho Android sau toàn phase API/web. Cho phép client
scaffold/UI/mock/loopback integration ngay; nghiệm thu candidate/quality, stability/web và
release/public/network/thiết bị thật vẫn cần gates riêng. Chưa có quality target số mới.
Backend local được giữ; #96 phải chứng minh auth/transport trước khi tích hợp writes.
Không mặc định JWT, tắt CSRF/Origin/Secure-cookie hoặc TLS validation.

## Owner và review

Tuấn sở hữu bootstrap/UI; Trí sở hữu API/session/upload/integration. PR Android của hai
người review chéo cho nhau theo yêu cầu bổ sung của owner: Trí→Tuấn, Tuấn→Trí.
canhtungdz giữ điều phối/merge sau gates, không được gọi đó là review thay hai bạn.

#82 và #84 chuyển về canhtungdz để điều phối/tiếp tục khi candidate sẵn; Trí giữ authorship
và PR89, cần bàn giao thay vì xóa/tạo lại đóng góp. Review92/93 và reviewer dự kiến81 chuyển
sang canhtungdz. Quang giữ79–81; Thảo giữ frontend/web85. Task đã hoàn thành không đổi author.

## Hệ quả / kiểm chứng

#94 điều phối; #95–#100 là lát cắt có acceptance riêng, không quota. Các owner tự nhận việc;
assignee chỉ là phân công. Hiện thư mục chứa hướng dẫn, chưa có executable project/APK.
Build/toolchain/CI được nghiệm thu trong95, không giảm Product checks cũ. Xem
[Android delivery](../team/android-delivery.md) và [Android README](../../android/README.md).
