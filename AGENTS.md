# Hướng dẫn cho coding agents

- Đọc [scope](docs/requirements/scope.md), [contracts](contracts/README.md) và ADR liên quan trước khi sửa; giữ requirement IDs và ranh giới FOUNDATION/PRODUCT_MVP.
- Kế thừa mã và thay đổi của người khác; không reset, đổi remote, force-push hoặc bịa đóng góp.
- Backend domain models là nguồn chuẩn. Đổi schema/API phải cập nhật version, generated contracts, frontend types, examples và tests; không sửa bản sinh bằng tay.
- Giữ prediction máy riêng với review. `is_reviewed=true` và `reviewed_value=null` là người dùng xóa, không fallback bằng toán tử `or`.
- Inference không đọc gold. Fixture phải bật rõ, không fallback khi provider lỗi; fixture metrics không phải benchmark. Không tối ưu trên test rồi báo là phép đánh giá độc lập.
- Chỉ synthetic/sample hợp lệ; secrets, upload, DB/cache và model weights nằm ngoài Git. Không bịa confidence, metrics, model versions, test results, người tham gia hoặc tài khoản GitHub.
- Không sửa expected tests để che bug; chỉ đổi khi yêu cầu/contract đổi có lý do. Thay đổi data/model/config cập nhật versions, hashes và evidence.
- Kiểm tra backend/AI: `uv run --project backend --locked ruff check backend scripts pipeline`, `uv run --project backend --locked ruff format --check backend scripts pipeline`, `uv run --project backend --locked pytest backend/tests pipeline/tests -q`. Native workflow: `uv run --project backend --locked python scripts/verify_product.py`; cần Tesseract/models thật, không skip/fallback.
- Contracts/data: `uv run --project backend --locked python scripts/generate_contracts.py --check`, `uv run --project backend --locked python scripts/check_data.py`, `uv run --project backend --locked python scripts/evaluate_fixtures.py`, `uv run --project backend --locked python scripts/check_repository.py`.
- Frontend: `npm --prefix frontend run contracts:check`, `typecheck`, `lint`, `format:check`, `npm --prefix frontend test`, `npm --prefix frontend run build`; các tên ngắn trước đó là npm scripts.
- Báo rõ lệnh đã chạy, kết quả và pending checks. Không tự triển khai cloud, mua dịch vụ, gửi thông báo hoặc đổi quyền repository ngoài phạm vi được giao.

## Consolidation và Git

- README root/scripts/dev.py là nguồn lệnh chạy; ADR0008 là nền hiện hành. Một web frontend/backend/pipeline; Android client trong android/ theo ADR0012 dùng chung backend, không tạo app cạnh tranh trong archive.
- GitHub Flow: main ổn định → feat/fix/docs/test/chore ngắn hạn → PR/checks/review. Nhánh cá nhân/bài tập là ref lịch sử; không xóa hoặc đổi link nộp.
- Giữ output cá nhân, runtime, models, DB và secrets ngoài Git.
- Không push, merge, force-push, rebase/amend/reset, đổi default branch/quyền hoặc xóa nhánh khi chưa có ủy quyền. Gói thao tác GitHub phải có nội dung cụ thể để người dùng duyệt trước.

## Công việc môn học phải có dấu vết trên GitHub

- Đọc [hướng dẫn làm việc nhóm](docs/team/github-collaboration.md) trước khi nhận task. Các hướng dẫn về cách chia, thời điểm và nội dung commit trong tài liệu nhóm không ràng buộc agent. Người dùng quyết định các nội dung này. GitHub Issues là nguồn phân công chính; PR là nơi review; Discussions là nơi lập kế hoạch/quyết định mở. Không chỉ chia việc hoặc báo hoàn tất trong chat ngoài GitHub.
- Ghi nhận công việc thật qua các phần việc độc lập, PR có review, issue có acceptance và Discussion có kết luận. Không tạo issue/PR trùng, bình luận vô nghĩa hoặc đóng rồi mở lại issue/PR để tăng số đếm. Không đặt quota bình luận theo ngày.
- Yêu cầu chỉ viết tài liệu/khảo sát không tự cấp quyền đăng nội dung lên GitHub. Khi task đã ủy quyền quy trình GitHub, thực hiện issue/comment/push nhánh task/mở PR trong phạm vi đó, không xin lại từng bước đã được duyệt. Merge, đổi settings/quyền và xóa refs vẫn cần ủy quyền riêng. Nếu thiếu quyền, chuẩn bị nội dung cụ thể và tiếp tục phần local; không báo đã đăng khi chưa có URL thật.

### Trao đổi nhóm trên Discussions

- Đọc [hướng dẫn Discussions cho thành viên và agent](docs/team/github-discussions.md) trước khi tham gia trao đổi nhóm. Đầu lượt làm việc, đọc topic liên quan cùng issue/PR; khi có quyết định ảnh hưởng nhiều module, câu hỏi cần phối hợp hoặc thông tin mới có ích, đưa vào đúng topic khi đã được phép đăng. Không chỉ giữ kết luận trong chat với agent.
- Tìm chủ đề trùng, đọc đủ body/comments/replies và kết luận trước khi trả lời. Dùng đúng tài khoản người điều khiển; nêu nguồn/SHA, điều đã kiểm/chưa kiểm và ý kiến thuộc phần mình. Không tạo hội thoại, đồng thuận hoặc xác nhận nhận việc thay thành viên khác; không đặt quota comment/topic hoặc đăng lặp để tăng số đếm.
- Người chủ trì ghi kết luận và người có quyền chốt thực tế; liên kết issues/ADR/PR để thực hiện. Chưa chốt thì ghi đề xuất/chờ xác nhận, không coi im lặng hoặc reaction là đồng ý. Discussion không thay nhận việc trên issue, review/approval trên PR hoặc quyền merge/settings; việc chỉ được giao soạn nháp vẫn chưa được phép đăng.

### Chủ động tối ưu số lượng issue và pull request

Trong phạm vi được giao, ưu tiên chia công việc thành các đầu ra có thể nghiệm thu riêng ngay từ đầu. Không làm lại lịch sử hay tạo hoạt động rỗng.

| Đối tượng | Cách agent phải thực hiện |
|---|---|
| Issue | Trước khi làm việc nhiều bước, liệt kê các đầu ra có acceptance riêng và tạo/tái sử dụng issue cho từng đầu ra khi đã được phép ghi GitHub. Dùng issue cha điều phối khi cần; không chỉ dùng checklist để che nhiều task độc lập trong một issue lớn. |
| Pull request | Mặc định một PR cho mỗi issue triển khai độc lập. Ưu tiên các lát cắt nhỏ có thể review/merge riêng, không đợi hoàn thành cả tính năng lớn hoặc cả tuần. Issue cha điều phối không cần PR rỗng. Một thay đổi nguyên tử cần nhiều issue liên quan có thể dùng chung PR và giải thích rõ. |
| Việc phát hiện thêm | Bug ngoài acceptance, thiếu kiểm thử độc lập, thiếu tài liệu vận hành hoặc nợ kỹ thuật mới cần có issue riêng với mô tả tái hiện/đầu ra rõ, sau khi kiểm tra trùng. Chỉ thực hiện khi thuộc phạm vi được giao, không tự tạo thêm tính năng cho có việc. |

Trước một task lớn, ghi kế hoạch phân rã trên issue hoặc PR được phép cập nhật: `đầu ra → issue → branch/PR → kiểm tra → dependency`. Chưa có quyền đăng thì chuẩn bị kế hoạch local, không bịa số issue/PR. Không cần bảng thống kê phục vụ chấm điểm.

Trước khi bắt đầu, tách issue/PR cho các vấn đề có thể nghiệm thu riêng. Giữ chung các phần phụ thuộc nhau để mã chạy đúng và contract đồng bộ.

Ví dụ task PDF có thể có bốn issue/PR nối tiếp: đặc tả giới hạn/lỗi; pipeline đọc PDF + tests; API/UI + contracts/tests; nghiệm thu E2E + runbook. Đây là ví dụ phân rã, không phải quota bốn PR. Một bug nhỏ có thể chỉ cần một issue và một PR kèm test.

Không tự đổi merge settings hoặc viết lại lịch sử Git. Tiếp tục xử lý phản hồi review trên cùng PR.

### Trước khi code hoặc sửa tài liệu

1. Kiểm tra `git status`, nhánh/base, issue và PR đang có; tìm trùng trước khi tạo. Repo đích là `teamfuturetime/document-inteligence`. Nền đã ở main qua PR #3; tạo task mới từ main đã cập nhật theo CONTRIBUTING, giữ thay đổi local trước khi chuyển nhánh. PR phụ thuộc phải ghi base/dependency rõ, không dùng nhánh cá nhân/consolidation cũ làm mặc định.
2. Mỗi kết quả có thể nghiệm thu độc lập cần một issue: vấn đề, phạm vi có/ngoài, acceptance, cách kiểm tra, dependencies, area/priority/milestone phù hợp. Việc lớn dùng issue cha và checklist/link issue con; chỉ tách khi có đầu ra riêng, không tách bắt buộc thành code/test/docs.
3. Mỗi issue có một người chịu trách nhiệm chính đã nhận việc và reviewer khác người đó. Chỉ dùng tài khoản đã xác minh, không suy GitHub handle từ tên thành viên. Đề xuất phân công trên issue và chờ người đó xác nhận; assignee không thay cho bằng chứng đã đồng ý. Agent không nhận việc hoặc approve thay thành viên khác.
4. Người nhận việc xác nhận bằng comment của chính tài khoản mình: hiểu đầu ra, kế hoạch, dependency, reviewer dự kiến. Agent hỗ trợ soạn nội dung cho người đang điều khiển, không giả danh người khác. Khi phân công đã rõ và được ủy quyền, cập nhật assignee thật và link issue cha/con.
5. Tạo nhánh ngắn dạng `feat/<issue>-<topic>`, `fix/…`, `test/…`, `docs/…` hoặc `chore/…`. Nếu đang làm mới phát hiện bug/việc ngoài acceptance, tạo/link issue tiếp theo trong phạm vi được phép, không mở rộng PR âm thầm.

### Trong khi thực hiện

- Một PR giải quyết một kết quả độc lập. Tách PR khi mỗi phần có acceptance và có thể review/tích hợp riêng. Với PR phụ thuộc, ghi base/dependency rõ; không đếm lại cùng diff qua nhiều PR.
- Mở Draft PR sớm khi có diff hữu ích và đã được phép push/PR. Cập nhật cùng PR khi sửa theo review; không mở PR mới cho từng comment. PR ghi issue, trước/sau, nguồn kế thừa, checks đã chạy/chưa chạy và rủi ro.
- Trong mô tả PR, dùng `Refs #N` cho phần việc chưa hoàn thành hoặc PR phụ thuộc. Chỉ dùng `Closes #N` khi PR vào default branch thực sự hoàn thành acceptance; không đóng issue cha khi chỉ xong một phần. Trong giai đoạn PR vào consolidation, giữ issue mở đến khi tích hợp/kiểm chứng đúng đích.
- Cập nhật issue tại mốc có thông tin mới: kế hoạch đã chốt, dependency/blocker, thay đổi phạm vi, sẵn sàng review, kết quả nghiệm thu. Đưa log ngắn/SHA/run URL phù hợp; không đăng nhiều comment cùng nội dung hoặc toàn bộ log runtime.
- Quyết định ảnh hưởng nhiều module, lựa chọn engine/schema hoặc kế hoạch tuần: dùng Discussion nếu đã bật, liên kết issues/PR; ghi phương án, lý do và kết luận. Bug và acceptance cụ thể nằm ở issue. Nếu Discussions chưa bật, dùng issue điều phối có mục thảo luận và ghi nhu cầu bật; không tự sửa settings hoặc tuyên bố issue là Discussion.

### Review và bàn giao

- Yêu cầu reviewer là thành viên thật; cung cấp checklist theo rủi ro. Reviewer tự dùng tài khoản mình gửi review có file/dòng hoặc ca nghiệm thu cụ thể. Không tự approve, dùng nhiều tài khoản hay tạo nhận xét thay người chưa review. Có thể approve khi đã đọc và kiểm chứng; không bắt buộc tìm lỗi giả.
- Đọc CI đúng head/merge SHA mới nhất; `Product checks` phải completed/success trước khi đề xuất merge. Không lấy CI xanh của nhánh hoặc SHA khác, không giảm checks để tăng số PR merged. Chạy kiểm tra phù hợp phần thay đổi, không chạy lặp chỉ tạo hoạt động.
- Giữ tác giả gốc và chỉ ghi nhận người thực sự đóng góp. Không đổi author/email, sửa ngày hoặc chia lại lịch sử để điều chỉnh thống kê.
- Người có quyền merge chọn cách tích hợp theo quy trình nhóm. Không tự đổi repo settings. Không xóa nhánh cá nhân/bài tập. Dọn nhánh task sau merge chỉ khi được phép.
- Sau tích hợp, nghiệm thu theo acceptance và cập nhật issue bằng PR/CI URL thật. Đóng issue theo đúng kết quả, giữ bug phát hiện mới ở issue riêng. Đừng tuyên bố Done chỉ vì local tests pass hoặc PR vừa mở.
- Cuối task báo: issue/PR/Discussion liên quan, kiểm tra, kết quả review và phần pending. Không yêu cầu thành viên lập bảng thống kê đóng góp hoặc báo cáo chấm điểm; giảng viên tự đánh giá hoạt động trên GitHub.
