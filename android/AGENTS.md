# Android agents

Kế thừa AGENTS.md root. Đọc README tại đây, docs/team/android-delivery.md và ADR0012
trước khi bắt đầu; backend domain/OpenAPI là nguồn chuẩn. Một Android client dùng chung
backend/OCR, không on-device OCR hoặc app/backend cạnh tranh.

- PR do congtri2103 tạo: request tuanqtb123-creator review.
- PR do tuanqtb123-creator tạo: request congtri2103 review.
- Quy tắc này áp dụng mọi PR Android, kể cả auth/network/build/acceptance; agent dùng đúng
  account của người điều khiển, không approve hoặc nhận việc thay reviewer.
- Bootstrap95 chưa có: không báo Gradle/APK đã chạy. Sau bootstrap chạy build/lint/unit
  tests và emulator checks phù hợp theo pins/commands đã được kiểm thực trong README.
- Không đổi backend auth/schema để tiện client; cần issue/diff/contract tests và review
  khi đổi thật. Session/CSRF/owner isolation, explicit-null/CAS và no-replay phải giữ.
- Chỉ synthetic/sample; không commit SDK/cache/build/keystore/tokens/uploads/DB/models.
- Mock/instrumented/native/backend/emulator/real device là các loại evidence khác nhau;
  ghi SHA/môi trường/commands và pending, không dùng mock làm nghiệm thu toàn luồng.
