# Acceptance đợt OCR local/web — #76

Packet ngày 02/12/2026, nguồn main `35e7776bf5dda3579318a8401b44d4f07dc79286`.
Theo ủy quyền xử lý/điều phối của owner canhtungdz, Codex soạn policy vận hành dưới đây.
Không suy đồng thuận thành viên; reviewer kiểm PR trước khi coi tài liệu đã tích hợp.
[Issue #76](https://github.com/teamfuturetime/document-inteligence/issues/76) ·
[Điều phối #40](https://github.com/teamfuturetime/document-inteligence/issues/40) ·
[Phạm vi mở rộng #12](https://github.com/teamfuturetime/document-inteligence/issues/12).

## Phạm vi và truy vết

Một frontend/backend/pipeline, SQLite; hóa đơn là luồng chính, đơn đề nghị hiện có phải giữ
regression. PNG/JPEG và PDF một trang theo contract hiện hành. Không mở loại tài liệu,
engine/model/vendor, cloud hoặc dữ liệu thật mới qua packet này.
App 0.6.0, SQLite schema 2, product/export 1.0.0 là phiên bản tại source trên;
mỗi run phải ghi phiên bản quan sát thực tế, không chép từ tài liệu làm bằng chứng runtime.

Giữ nguyên IDs và assertions của [ma trận tích hợp](integration-acceptance.md).
Ma trận 22/11 là lịch sử coverage, không sửa kết quả cũ thành run mới.

| COURSE_REQUIRED | Ca bắt buộc kế thừa |
|---|---|
| OCR và schema extraction | O1, P1/P2, G1; inference native không đọc gold |
| Confidence và validation | G1, C1; heuristic không phải xác suất calibrated |
| Review/sửa kết quả | R1/R2, A1/A2, S1; explicit-null và CAS/owner |
| Export JSON persisted | C1, H1, X1 |
| Synthetic/sample và provenance | G1, O1; hashes/split/source và quyền sử dụng |
| Vận hành/bảo toàn dữ liệu | U1–U3, O2/O3, N1, B1/B2, H1 |

Source hiện có staged restore #62 và reconnect UI #65 đã tích hợp; lượt nghiệm thu mới
phải bao phủ B1/B2 cùng fault/no-overwrite/lost-ACK và A2/S1 cùng disconnect/cross-tab,
không chỉ kiểm HTTP health. N1 vẫn best-effort theo ADR0009.

## Split và phép so sánh

1. Giữ dataset/manifest/splits hiện hành và parent grouping; chạy data audit trước run.
   Không thay gold, font/generator, split hoặc model weights để tăng kết quả.
2. #78 được thu inventory và chạy baseline **development/validation** theo
   [protocol đánh giá](../ml/evaluation-protocol.md) hiện có. Không cần một ngưỡng accuracy
   mới để đo baseline; không chạy test holdout. Missing runtime/models là Blocked.
3. #79 phân tích root cause trên development: OCR chữ/geometry khác mapping,
   normalization và abstention. Validation dùng xác nhận lựa chọn đã nêu trong protocol,
   không liên tục xem rồi mở rộng sweep. Ghi toàn bộ variants đã thử, kể cả bị loại.
4. #80/#81 chỉ thử hypothesis bounded từ #79, chốt protocol trước validation. Có thể
   chọn no-change khi không có cải thiện có căn cứ. Trên cùng inputs/engine/models/rules,
   so counts trước/sau theo document type/field, support, exclusions, absent/unreadable,
   extra-fill và latency/budget. Mẫu số 0 là null, không quy thành 100%.
5. Không nhận candidate nếu có regression chưa giải thích trên control/required fields,
   bịa evidence, vượt budget contract hoặc làm yếu assertion. Nếu trade-off còn mở,
   ghi Pending và xin owner quyết định bằng artifacts cụ thể; không tự chọn theo micro-F1
   trong khi giấu per-field regression. Đây là gate kỹ thuật, không phải target accuracy số.

## Freeze và holdout

Freeze receipt phải ghi: source SHA/dirty state, manifest/split/input hashes, engine và
model hashes, preprocessing/PSM/languages/config, rules/normalization versions và hashes,
command, toolchain/OS/hardware thực, predictions/tokens/report hashes, output path mới,
protocol/variant history và người review. Không đưa DB/uploads/secrets/weights vào Git.

#81 bàn giao candidate có receipt hoặc no-change có evidence; #82 nhận development
source + frozen tokens/geometry + expected extraction + root-cause evidence. Tái hiện
mapping sai bằng regression RED trước sửa; paired before/after dùng cùng frozen OCR.
Không chạy lại OCR với config khác rồi nhận chênh lệch đó là cải thiện extraction.
#83 đánh giá confidence/abstention riêng sau extraction; không tune confidence trên test.

Chỉ mở test holdout sau khi toàn candidate (kể cả extraction/confidence) đã freeze và
reviewer kiểm receipt. Ghi mọi lần đã truy cập/đo/chọn theo test. Nếu test đã được dùng
để tune hoặc đọc kết quả lặp để chọn candidate, ghi contamination; không gọi lần chạy đó
là independent evaluation. Phép đánh giá độc lập mới cần holdout chưa sử dụng có version
và quyền dữ liệu được duyệt riêng. Không tự tạo dataset mới hay giấu lịch sử test.

## Go/no-go theo phase

| Gate | Đầu ra cần đủ | Chưa đủ thì |
|---|---|---|
| Đo baseline #78 | Existing split policy, provenance/data checks, native dev/validation output | Blocked nếu thiếu engine/data; không fixture fallback |
| Candidate local #79–#83 | Root causes, bounded experiments, freeze receipt, paired reports, required regressions | Tiếp tục experiment/no-change có evidence; chưa tuyên bố chất lượng sản phẩm đạt |
| Stability #84 | Integrated candidate SHA, native local/session/restore/worker/error paths, kết quả từng ca | Không nhận CI/fixture là accuracy hoặc nhận source các nhánh rời là main |
| Web local #85 | #84 + readiness/reconnect tích hợp, browser review/null/CAS/owner/export/evidence | Không chuyển phase chỉ vì local tests hoặc PR đã mở |
| Common contract/adapters và OCR API | Owner chốt scope, web local acceptance, quyết định quality còn mở, contract/adapter acceptance riêng | Chưa chọn vendor/gọi API/trả phí/deploy |
| Android song song | Theo [ADR0012](../decisions/0012-parallel-android-client.md): cho phép scaffold/UI/emulator integration trước candidate cuối | Nghiệm thu Android/native và quality/release theo gate riêng; không OCR on-device |

**Quality target số: OPEN, chưa được owner xác nhận.** Không tự đặt phần trăm/ETA hoặc
mượn rubric chưa có. Baseline, triage và bounded experiments có thể tiến hành theo policy
trên; quyết định sản phẩm đủ chất lượng/chuyển phase sau vẫn Pending tới khi owner xem
reports và ghi tiêu chí/ngoại lệ cụ thể ở #76/#40. Không yêu cầu phải có cải thiện giả để
đóng một thí nghiệm; no-change vẫn phải có candidate evidence và review.

## Bàn giao và kiểm chứng

Tuấn #78 bàn giao baseline → Quang #79 triage → #80 preprocessing decision → #81 frozen
recognition → Trí #82 extraction → #83 confidence → #84 stability → #85 web local.
Quang có thể góp ý preparation #89 ngay, không cần đợi baseline; review preparation
không là final implementation approval. Các owner tự xác nhận nhận việc/bàn giao trên issue.

Dùng lệnh/checks trong ma trận tích hợp và README, output mới cho từng run; browser suites
chạy tuần tự. #78 dùng evaluate_model trên development/validation, không test holdout.
Packet này chỉ tài liệu/policy: chưa có benchmark/runtime run mới, không đổi code hoặc
contracts, không làm các gates triển khai tự chuyển Done. Issue #76 chỉ đóng sau PR
review/integration và acceptance; quality target OPEN được giữ rõ trong quyết định.
