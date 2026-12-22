# Đóng góp vào nền OCR hóa đơn

[Nhận việc, phân công, commits, PR, review và Discussions trên GitHub](docs/team/github-collaboration.md) là hướng dẫn phối hợp của môn học. Mỗi task cần issue và bằng chứng thật; chia theo đầu ra độc lập, không tạo hoạt động rỗng để tăng thống kê.

Thành viên dùng agent đọc thêm [hướng dẫn Discussions và prompt giao agent](docs/team/github-discussions.md): trao đổi phương án/kế hoạch trong Discussion, nhận việc trên issue, review mã trên PR; kết luận cần có nguồn và người chốt thực tế.

[README gốc](README.md) là điểm chạy duy nhất. Nền được chọn tại [ADR0008](docs/decisions/0008-primary-invoice-platform.md); mặc định local, có [session tùy chọn](docs/operations/auth-ownership.md) và [Android dùng chung backend](android/README.md). Đọc [contracts](contracts/README.md) trước khi đổi API và [inventory](docs/branch-inventory.md) trước khi port.

## GitHub Flow

1. Chọn một issue/task có problem, phạm vi, acceptance, dependencies, dữ liệu synthetic và cách kiểm tra (Definition of Ready).
2. Nền đã ở main: giữ thay đổi local trên đúng nhánh trước, chạy `git fetch origin`, `git switch main`, `git pull --ff-only origin main`, rồi `git switch -c feat/<issue>-<task>` (hoặc fix/docs/test/refactor/chore). Không tạo task mới từ nhánh consolidation/cá nhân cũ. PR phụ thuộc chỉ dùng base khác khi đã ghi dependency rõ và thống nhất với người điều phối.
3. Người dùng quyết định nội dung, số lượng và thời điểm commit khi làm với agent. Trước mỗi commit xem status/diff, stage đường dẫn cụ thể, xem staged diff và `git diff --cached --check`; không include file của người khác/output/runtime/secret.
4. Chạy `python scripts/dev.py check`; thay OCR/workflow còn cần `ocr`/`e2e`, thay dataset/config giữ hashes/version/evidence. Đẩy nhánh hoặc tạo PR chỉ khi được ủy quyền. PR đích main, dùng template, ghi lệnh/kết quả/phần chưa chạy. Không coi test với doubles là OCR/provider thật.
5. `Product checks` phải đạt đủ sáu jobs: Backend checks, Frontend checks, Windows launcher checks, Evaluation regression, OCR integration, Browser E2E. Windows job kiểm entry point setup/frontend-check với runtime pins và launcher thật; không thay native OCR/browser trên Linux. Không path filters có thể làm required check mất ở docs-only PR; không continue-on-error. Remote evidence và settings đã xác minh tại [publication record](docs/github-publication.md); luôn kiểm đúng SHA hiện tại. Thêm job không tự đổi repository settings; gate và inventory nằm trong workflow và `.github/required-checks.json`.
6. Ít nhất một reviewer khác duyệt nghiệp vụ, contract/null/revision/evidence và diff. Giải quyết hội thoại, cập nhật nhánh bằng merge từ main nếu cần rồi chạy checks lại. Không tự merge; reviewer/team quyết định. Merge nền bằng merge commit để bảo toàn original commits/authorship; không rewrite lịch sử.

Không amend/rebase/reset/force-push hoặc xóa nhánh khi chưa được yêu cầu. Nhánh cá nhân và submission refs giữ làm tham chiếu; chỉ dọn khi có bằng chứng giá trị được bảo toàn và tác giả đồng ý. Không tự gán CODEOWNERS từ kế hoạch phân công cũ.

## Definition of Done

Hành vi đúng acceptance, kiểm tra phù hợp thực sự pass, hướng dẫn chạy tái lập được, generated contracts/types/examples đồng bộ nếu đổi domain, prediction/review tách biệt, dữ liệu/model/config có version/hashes, không secret/PII/runtime artifacts, diff hiểu được và review hoàn tất trước merge. Không dùng commit count, coverage đơn độc hoặc synthetic score để tuyên bố chất lượng sản phẩm.

Theo dõi [milestone hiện hành](https://github.com/teamfuturetime/document-inteligence/milestones). [Approval package](docs/governance/github-setup.md) ghi bối cảnh ban đầu; ID CONS-* là mã local được ánh xạ tới Issues #4–#12 tại publication record. [Backlog foundation cũ](docs/planning/backlog.md) là lịch sử. License/security contact/owner volunteers chưa được xác nhận; không tạo LICENSE hoặc CODEOWNERS giả.

## Bàn giao và review chéo

Dùng `Refs #N` cho lát cắt hoặc dependency, `Closes #N` khi tích hợp vào main đáp ứng toàn bộ acceptance. Link Discussion và ADR khi đổi hành vi nhiều module. Ghi phạm vi AI hỗ trợ và phần người viết đã kiểm chứng. Chọn reviewer độc lập theo rủi ro, luân phiên khi phù hợp. Ví dụ, thay đổi schema cần người kiểm cả backend và client tiêu thụ. Với Android, kiểm thêm [build, JVM, lint và emulator](android/README.md). Ghi rõ đâu là mock, native và live.
