# Export sau merge #262 — trạng thái cho Owner

Đối chiếu GitHub API và Git ngày 21/12/2026 (Asia/Saigon), base cho #141 là
`3ddf4cd605c35af8c502aabceb054d26cd2602cc`. Đây là xác minh post-merge,
không phải chạy lại toàn bộ acceptance. Thảo/Owner quyết định acceptance và đóng
issues; agent không merge, đóng issue hoặc thay gates #84/#85.

## PR #262: actual metadata, review và CI

- [PR #262](https://github.com/teamfuturetime/document-inteligence/pull/262) MERGED
  lúc `2026-12-20T18:39:00Z`, actual merge
  [`a172ebec35bc56e4ad58ee00ef8196118b409c84`](https://github.com/teamfuturetime/document-inteligence/commit/a172ebec35bc56e4ad58ee00ef8196118b409c84).
  Final HEAD `87e833c09cca9d1887bc722cd3ae0bdc8adc3d1f`, base trước merge
  `547b60310a01370f1fdbdce911a2b0fb3a84e986`. PR body còn mô tả 2beaef2/CI
  IN PROGRESS và chưa bắt đầu141: đó là handoff cũ, không phải trạng thái hiện tại.
- [Review mới nhất của Tùng](https://github.com/teamfuturetime/document-inteligence/pull/262#pullrequestreview-6431776990)
  APPROVED phần harness/report; GitHub `commit_id=87e833c0`, trong khi body ghi
  re-review `d5602bad`/base874f522. Ghi cả hai nguồn, không tự sửa lịch sử hoặc
  khẳng định reviewer chạy lại trên87e. Review trước đã DISMISSED; không có review
  mới của Trí tại snapshot. PR có 0 issue comments/0 inline comments; hai review
  submissions là discussion hiện có. Request Trí còn pending; không suy im lặng
  thành sign-off. Không request Quang theo brief hiện hành.
- `git diff d5602bad 87e833c0` chỉ năm files Android native-Google tests/report từ
  #257, không đổi harness export hoặc production export. Đây là attribution source,
  không phải phép chạy mới hoặc lý do thay verdict reviewer.
- [Final PR Product CI50663436308](https://github.com/teamfuturetime/document-inteligence/actions/runs/50663436308):
  pull_request, HEAD87e833c0, attempt1, completed/success; **7/7 jobs** gồm Product
  checks. [Integrated Product CI50664405231](https://github.com/teamfuturetime/document-inteligence/actions/runs/50664405231):
  push/main đúng merge a172ebec, completed/success.
- Latest base main3ddf4cd6: [Product CI50674602952](https://github.com/teamfuturetime/document-inteligence/actions/runs/50674602952)
  và [Android CI50674602919](https://github.com/teamfuturetime/document-inteligence/actions/runs/50674602919)
  completed/success. CI từ xa không phải local execution #141.

## Bảng 10 issues: implementation khác acceptance

Tất cả CI integrated dưới đây đã đối chiếu event push/main, exact SHA và
completed/success qua API; là evidence lịch sử, không phải lượt thực thi mới.
Các issue #132–#140 đều đã có implementation merged. #135 đã CLOSED từ trước;
các issue còn lại trong bảng OPEN tại snapshot. Không đổi trạng thái issue.

| Issue | PR / actual merge SHA | Integrated CI | Evidence | Review / acceptance decision | Gate còn thiếu |
| --- | --- | --- | --- | --- | --- |
| [#132](https://github.com/teamfuturetime/document-inteligence/issues/132) XLSX API | [#193](https://github.com/teamfuturetime/document-inteligence/pull/193) / `128210bb` | [50498033535](https://github.com/teamfuturetime/document-inteligence/actions/runs/50498033535) SUCCESS | [XLSX v2 / Excel report](xlsx-invoice-v2-2026-12-19.md), #140 report bên dưới | Tùng approve scope v2; approval Quang cũ DISMISSED. [Handoff](https://github.com/teamfuturetime/document-inteligence/issues/132#issuecomment-7868746920) chưa chốt acceptance | Owner quyết định gate re-review cũ/phạm vi và acceptance; không tự request Quang hoặc coi reviewer mới là waiver |
| [#133](https://github.com/teamfuturetime/document-inteligence/issues/133) XLSX web | [#233](https://github.com/teamfuturetime/document-inteligence/pull/233) / `5f3ff5f1` | [50504369239](https://github.com/teamfuturetime/document-inteligence/actions/runs/50504369239) SUCCESS | [Web XLSX handoff](https://github.com/teamfuturetime/document-inteligence/issues/133#issuecomment-7869162484), #140 | Tùng APPROVED implementation; chưa có comment nghiệm thu integrated | Acceptance riêng và dependency132 PENDING |
| [#134](https://github.com/teamfuturetime/document-inteligence/issues/134) DOCX API | [#234](https://github.com/teamfuturetime/document-inteligence/pull/234) / `530bdf40` | [50521004308](https://github.com/teamfuturetime/document-inteligence/actions/runs/50521004308) SUCCESS | [DOCX report](docx-export-134-2026-12-20.md), #140 | Trí APPROVED kỹ thuật, review ghi scope confirmation Tùng/primary review cũ còn riêng | Owner quyết định scope/gates và acceptance; không tự coi merge là đã xác nhận |
| [#135](https://github.com/teamfuturetime/document-inteligence/issues/135) DOCX web | [#236](https://github.com/teamfuturetime/document-inteligence/pull/236) / `72139f67` | [50525545792](https://github.com/teamfuturetime/document-inteligence/actions/runs/50525545792) SUCCESS | [Web DOCX report](web-docx-export-135-2026-12-20.md) | Trí APPROVED; [quyết định nghiệm thu](https://github.com/teamfuturetime/document-inteligence/issues/135#issuecomment-7872804152); đã CLOSED COMPLETED | Không có gate mới cho135; không lan acceptance sang134 |
| [#136](https://github.com/teamfuturetime/document-inteligence/issues/136) PNG API | [#249](https://github.com/teamfuturetime/document-inteligence/pull/249) / `c815def6` | [50588265143](https://github.com/teamfuturetime/document-inteligence/actions/runs/50588265143) SUCCESS | [PNG report](png-export-136-2026-12-20.md), #140 | Trí APPROVED kỹ thuật, giữ scope confirmation/primary gate cũ riêng | Owner quyết định scope/gates còn lại, final acceptance PENDING |
| [#137](https://github.com/teamfuturetime/document-inteligence/issues/137) PNG web | [#250](https://github.com/teamfuturetime/document-inteligence/pull/250) / `6afe1880` | [50606011093](https://github.com/teamfuturetime/document-inteligence/actions/runs/50606011093) SUCCESS | [Web PNG report](web-png-export-137-2026-12-20.md), #140 | Tuấn APPROVED, có native/controlled probes với giới hạn ghi trong review; chưa có integrated acceptance comment | Owner/reviewers Trí/Tùng chốt acceptance riêng, không nhận thay review của họ |
| [#138](https://github.com/teamfuturetime/document-inteligence/issues/138) PPTX API | [#252](https://github.com/teamfuturetime/document-inteligence/pull/252) / `66d7951d` | [50619781598](https://github.com/teamfuturetime/document-inteligence/actions/runs/50619781598) SUCCESS | [PPTX report](pptx-export-138-2026-12-20.md), #140 | Trí APPROVED với evidence riêng; Tuấn COMMENT giữ EG252-01/02, không nhận approval thay reviewer khác | Đối chiếu/resolution evidence gaps và quyết định nghiệm thu; không coi author packet đã được nhận |
| [#139](https://github.com/teamfuturetime/document-inteligence/issues/139) PPTX web | [#260](https://github.com/teamfuturetime/document-inteligence/pull/260) / `9dce3c0b` | [50650914431](https://github.com/teamfuturetime/document-inteligence/actions/runs/50650914431) SUCCESS | [Web PPTX report](web-pptx-export-139-2026-12-20.md), #140 | Trí APPROVED, Tuấn COMMENT nêu hạn chế; không thay review Tùng | Review/acceptance riêng PENDING |
| [#140](https://github.com/teamfuturetime/document-inteligence/issues/140) đa format | [#262](https://github.com/teamfuturetime/document-inteligence/pull/262) / `a172ebec` | [50664405231](https://github.com/teamfuturetime/document-inteligence/actions/runs/50664405231) SUCCESS | [Current matrix](../testing/export-acceptance-140.md), [report c753](export-acceptance-140-sync-c7539ed0.md) | Tùng APPROVED harness/report, không human visual sign-off; discrepancy HEAD như trên | Packet delivery, review Trí, dependency decisions, Owner final acceptance PENDING |
| [#141](https://github.com/teamfuturetime/document-inteligence/issues/141) runbook | `docs/141-export-runbook`, base `3ddf4cd6`; PR trong handoff GitHub | Chưa integrated: NOT RUN | [Runbook](../product/export-runbook.md), [walkthrough](export-runbook-141.md) | Owner cho phép implementation; final acceptance PENDING theo140 | PR review Trí/Tùng, final-head Product CI, merge do người có quyền, dependency140 và Owner acceptance |

Đối với các gate cũ nhắc Quang ở132/134/136, đây là ghi nhận chưa có quyết định
nghiệm thu, không phải yêu cầu Quang review mới. Brief hiện hành chỉ định Trí/Tùng;
không tự viết lại acceptance hoặc xác nhận thay Owner. #128 vẫn OPEN, chưa đủ
điều kiện đóng cha. #84/#85 giữ nguyên.

## Evidence hiện hành, execution attribution và delivery

Current matrix và report c753 có nội dung không đổi từ docs commit2beaef2 tới
base3ddf4cd6. Git blob SHA256 (LF): matrix
`b39af78759f5b1c921de06e307333c916e9c4c165f9e7f5e3747eef18a7ad0e8`, report
`5b35a9d32db7098be5e7100fa39f487950eb2fec872a9cc1845b42f9fe9ae160`.
Không đổi execution SHA để khớp final PR/main metadata.

| Loại evidence | Thực tế ghi trong #140, không phải chạy mới #141 |
| --- | --- |
| Đã chạy native | App `c7539ed02163925fe171324e690d06c606273321`, harness `0c5e728351ac54fdf6db75aa6374ad9856f6c229`, cả hai clean. Tesseract thật/browser/backend/SQLite cho invoice PNG/JPEG/PDF và application; native verifier20local+26session. |
| Synthetic Google transport / doubles | Invoice v2 dùng Google transport synthetic, backend/SQLite/browser thật; không Google live. HTTP doubles/TestClient faults cho một phần negatives, không gọi mọi lỗi là native outage. |
| File/readback | 27 UI originals:5JSON/5XLSX/6DOCX/5PNG/6PPTX, 27receipts; metadata/data đối chiếu cùng persisted document/run/revision. Long canonical JSON qua API riêng không phải UI file thứ28. |
| Agent visual inspection | Codex đã xem63panels, đủ5PNG/25DOCXpages/74PPTXslides trên LibreOffice24.2.7.2/NotoSans2.008/Poppler24.02.0; không phải independent human QA. |
| Full local checks lịch sử | 1189PASS/3FAIL/7SKIP vì Windows symlink privilege. Không đổi thành local PASS nhờ CI Linux. Appc753 CI Linux1199PASS thuộc50659259764. |
| Human sign-off | Packet chưa có delivery receipt/reviewer-accessible URL; final140/128 PENDING. Review source không đồng nghĩa visual acceptance. |
| NOT RUN | Microsoft Word/PowerPoint compatibility, Google live, independent human visual QA. Excel desktop lịch sử132/133 chỉ đúng phạm vi report riêng. |

`git diff c7539ed0 3ddf4cd6 -- frontend/src backend/src pipeline/src contracts`
rỗng. Diff rộng hơn có export harness140 và Android tests257; không có production
export change cần chạy lại toàn bộ140. Đối chiếu này cho phép tái sử dụng evidence
với attribution, không biến capture c753 thành execution trên3ddf.

Packet local giữ tại worktree140:
`runtime/verification/export-140/fresh-c7539ed0/export-140-integrated-main-c7539ed0-0c5e728.zip`,
6,866,035bytes/136entries, SHA256
`f1712b4c846ce984ccf8fecade66811d035c0d176553782d6eb9b91be6802ce8`.
Local locator và checksum không chứng minh reviewer đã nhận. **Delivery PENDING**;
Owner có thể attach sanitized ZIP vào PR262 hoặc cung cấp artifact mechanism
được phép, sau đó reviewer xác nhận truy cập/nội dung. Không sửa workflow/settings
hay tự tạo release/dịch vụ để phát packet. Report9dce và preliminary82db là lịch sử.

## Đề xuất để Owner quyết định

#135 đã có quyết định hoàn tất và CLOSED từ trước. Các issue132–134/136–139 đã có
implementation, integrated CI và technical evidence để Owner xem xét nghiệm thu;
chưa đủ cơ sở tự đóng khi các gate trong bảng chưa được giải quyết. Ưu tiên giao
packet140, chốt nhận xét/gates còn lại rồi ghi acceptance từng issue. #140/#128
chưa đủ điều kiện đóng; #141 có thể review tài liệu song song, final acceptance
tiếp tục PENDING. Chưa đề xuất đóng mới issue nào khi các gate này chưa được chốt;
agent không đóng issue nào trong lượt này.
