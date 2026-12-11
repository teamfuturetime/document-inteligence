# Packet bàn giao extraction — #82

Trạng thái: **chuẩn bị, chưa đủ đầu vào để sửa rules**. [Issue #82](https://github.com/teamfuturetime/document-inteligence/issues/82)
do canhtungdz tiếp tục theo điều phối04/12; giữ nguyên phần chuẩn bị và authorship của
congtri2103 trên cùng PR89. Reviewer dự kiến NhatquangPham, chưa coi là đã nhận review.
Packet này phục vụ bàn giao giữa các task hiện có, không chọn OCR candidate hoặc thay
[evaluation protocol](evaluation-protocol.md). Nhánh triển khai bắt đầu từ main `35e7776`.

## Đầu vào cần nhận

| Nguồn / owner theo issue | Đầu ra cần dẫn link trước implementation |
| --- | --- |
| [#76](https://github.com/teamfuturetime/document-inteligence/issues/76) / canhtungdz | Acceptance, split policy, tiêu chí chọn/freeze candidate và quyết định quality còn mở |
| [#78](https://github.com/teamfuturetime/document-inteligence/issues/78) / tuanqtb123-creator | Baseline development/validation mới: predictions, tokens, reports, counts/support và source/runtime/model/config/data hashes |
| [#79](https://github.com/teamfuturetime/document-inteligence/issues/79) / NhatquangPham | Development triage theo sample/field: OCR chữ/segmentation hay mapping/normalization, expected vs predicted và evidence; unknown giữ unknown |
| [#80](https://github.com/teamfuturetime/document-inteligence/issues/80) / NhatquangPham | Quyết định preprocessing, kể cả no-change có evidence; config/hash và source-frame transform được chốt |
| [#81](https://github.com/teamfuturetime/document-inteligence/issues/81) / NhatquangPham | Recognition candidate đã freeze hoặc no-change có evidence, cùng config/model/runtime hashes và quyết định chọn trên development/validation |

Assignee không chứng minh các đầu ra đã có. Các ô trong [template](extraction-candidate-packet.json)
để `null` cho đến khi có nguồn thật; `eligible_for_fix_acceptance=false` cho bản mẫu.
Không dùng report ngày 24/10 hoặc 15 controls tổng hợp của lượt chuẩn bị thay baseline mới.

## Receipt dependency ngày08/12/2026

#76/#78 đã nghiệm thu; baseline versioned nằm trong
[packet #78](../reports/ocr-baseline-2026-12-02/README.md).
[#79 đã nghiệm thu](https://github.com/teamfuturetime/document-inteligence/issues/79#issuecomment-7516500337)
sau PR92 và CI main; [triage](../reports/ocr-triage-2026-12-03/README.md) phân biệt
bốn lỗi token giá trị và một nhãn OCR làm literal mapping không có candidate.
[#80 chốt reject scale1,25, giữ1,0](https://github.com/teamfuturetime/document-inteligence/issues/80#issuecomment-7516502127);
PR93 vẫn chờ integration/CI receipt, nên không đánh dấu gate này accepted.

#81 vẫn do NhatquangPham phụ trách và chưa freeze candidate. Vì vậy mọi provenance/case/
paired-validation của candidate trong template vẫn null, `eligible_for_fix_acceptance=false`.
Không lấy token baseline hoặc diagnostic sửa nhãn của #79 thay token candidate, không suy
no-change extraction từ các controls lịch sử. Không đổi rules/aliases/confidence/schema.
CI browser failure của head90bf84c đã được bàn giao ở PR89; follow-up harness PR123 xử lý
overlap session/readiness thuộc #113, không nới assertion hoặc rerun để che failure này.

## Lập packet cho từng root cause

1. Dẫn development sample/field từ triage #79 và candidate #81; ghi split, SHA source,
   geometry/frame, tokens JSON cùng hash, engine/models/preprocessing/recognition provenance.
   Không chọn case từ holdout. Artifact bàn giao chỉ chứa synthetic/sample được phép,
   không chứa tài khoản, cookies, uploads/DB người dùng hoặc model weights.
2. Đối chiếu label/value/continuation với tokens và nguồn ảnh. Nếu chữ hoặc segmentation
   sai thì phân loại recognition/geometry; không tự gọi mọi missing field là lỗi mapping.
   Expected prediction cần căn cứ độc lập; dữ liệu bị che không được suy ra.
3. Chốt current/expected raw value, normalized value, observation, candidate semantics và
   evidence token IDs cho field cần sửa. Mỗi field non-null phải có token IDs tồn tại và
   evidence phù hợp. Reviewed values không là prediction đầu vào hoặc ground truth tự tạo.
4. Tái hiện regression RED trên đúng frozen tokens trước khi sửa. Chọn controls đúng,
   ambiguous, absent và unreadable có evidence riêng. Placeholder tokens chỉ chứng minh
   không fill trên tokens đó, không chứng minh OCR đọc được ảnh unreadable.
5. Sửa một root cause cùng regression trong một commit hoàn chỉnh trên PR của #82.
   Không thêm fuzzy aliases toàn cục hoặc thay validation để nhận giá trị thiếu evidence.
   Giữ leading zeros, dấu Việt, ngày nhìn thấy nhưng sai, integer VND và abstention khi conflict;
   currency cần label/suffix thấy được, không suy từ locale.

## Paired validation sau khi gates mở

So before/after extraction trên **cùng frozen OCR tokens và config** để tách tác động mapping
khỏi recognition. Ghi source/rules/normalization versions và hashes của hai phía, output path
mới, counts/support/exclusions và ảnh hưởng theo invoice/application, field và observation.
Không ghi đè baseline; development dùng chọn root cause, validation kiểm proposal đã chốt,
không tune test holdout. Quality target lấy quyết định thật từ #76, không đặt con số trong packet này.

Nếu candidate không còn lỗi mapping được chứng minh, bàn giao no-change kèm dữ liệu thực.
Controls tổng hợp đạt không đủ căn cứ cho kết luận đó. Khi rules/config đổi, cập nhật
version/hash/evidence tương ứng; thay domain/API nếu thật cần phải giải thích và generate
contracts/types/examples từ backend domain, không sửa generated files bằng tay.

## Controls và checks sẵn có

Code audit dùng [extraction](../../pipeline/src/document_pipeline/extraction.py),
[normalization](../../pipeline/src/document_pipeline/normalization.py) và
[literal-label rules](../../pipeline/src/document_pipeline/resources/fields.json).
Các regressions hiện có trong [test_pipeline.py](../../pipeline/tests/test_pipeline.py)
bao phủ leading zeros, continuation, candidate conflict, không tự fill currency,
abstention có evidence, Unicode offsets và normalization ngày/số tiền.

Từ root, sau setup theo README:

```sh
uv run --project backend --locked pytest pipeline/tests/test_pipeline.py -q -k 'extraction or absent or low_score or label_folding or normalization'
```

[Lượt chuẩn bị ngày 27/11](https://github.com/teamfuturetime/document-inteligence/issues/82#issuecomment-7223692031)
trên `b355a284be53867e94fed18b4c8c559b1a93ac4b` đạt 11 regressions và 15 controls
handcrafted ngoài repo. Đây là evidence lịch sử của preparation, không là run native,
development/validation benchmark hoặc kết quả candidate. Probe/JSON controls chưa là artifact
versioned trong repo; không dùng nó thay regression RED/candidate packet. Rules hash tại lần đó:
`10e7c040a535cbdbeac240f68a24d0f7149041619d131ec190e6a2d5937eebcd`.

Khi có implementation: chạy full backend/pipeline, Ruff/format, data/frozen evaluator
regression, native invoice/application/PDF workflow; contracts/frontend checks nếu contract
đổi, và Product checks trên exact head. Ghi rõ doubles, native execution và CI evidence.
Giữ Draft khi chưa có candidate/root cause và review tích hợp; không đóng #82 theo packet mẫu.
