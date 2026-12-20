# Khảo sát PaddleOCR CPU cho Local — #238

Nguồn nền `main@6afe1880`, [#237](https://github.com/teamfuturetime/document-inteligence/issues/237), [#238](https://github.com/teamfuturetime/document-inteligence/issues/238). Ngày khảo sát 20/12/2026. Mục tiêu là thêm tùy chọn OCR thử nghiệm cho hóa đơn, kế thừa [Tesseract #81](issue81-recognition.md) và quy trình review/export đã có. Tesseract vẫn mặc định; không thay Gemini/Gemma, Android, web, schema hoặc quy tắc trích xuất. Mọi so sánh là development synthetic, không dùng holdout để chọn model.

Pipeline hiện đọc PNG/JPEG/PDF, chuẩn hóa ảnh và trả `PreparedImage` kèm phép chiếu về nguồn, sau đó recognition → extraction → `InferenceResult` → domain backend. Adapter mới chỉ thay nhận dạng, giữ phần xử lý ảnh và extraction. Tham chiếu [service](../../../pipeline/src/document_pipeline/service.py), [preprocessing](../../../pipeline/src/document_pipeline/preprocessing.py) và [models](../../../pipeline/src/document_pipeline/models.py). Không tạo app hoặc API cạnh tranh.

## Môi trường và tương thích phiên bản

Máy khảo sát: Windows 11 Pro 64-bit, Intel Core i7-11850H, 8 core/16 logical processors, AMD64. Backend lock yêu cầu CPython 3.14 (`3.14.5` thực tế). `uv python list --only-installed` còn có CPython 3.12.15 x86-64. Metadata [PaddlePaddle 3.3.1](https://pypi.org/project/paddlepaddle/3.3.1/) có wheel Windows `cp312-cp312-win_amd64` (104.794.793 bytes) và `cp313`, không có `cp314`. Linux x86-64 cũng có wheel `cp312`; chưa chạy Linux. Không hạ Python của backend và không import Paddle vào process Python 3.14. Đề xuất venv riêng CPython 3.12 và worker IPC bounded, để cài mặc định/CI vẫn không cần Paddle.

Chọn thử `paddlepaddle==3.3.1` CPU, `paddleocr==3.6.0`, `paddlex==3.6.0`, theo [metadata PaddleOCR](https://pypi.org/project/paddleocr/3.6.0/) yêu cầu PaddleX OCR core 3.6.x. Dùng API v3.6 có tài liệu phiên bản cụ thể; không mặc định theo bản newest 3.8.0. Giải quyết transitive deps, khóa wheel/hashes và smoke test thật ở #239. Không suy ra tương thích native từ metadata wheel.

## Detector đề xuất

Chọn `PP-OCRv5_mobile_det` tại [model card và revision gốc](https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det/tree/0d63e78e2b680928f6b1747d76a08db6e645efb7). Metadata ghi weights 4.692.937 bytes. Detector chỉ định vị dòng chữ/polygon, không nhận dạng tiếng Việt. Ưu tiên model mobile cho máy CPU; không lấy tốc độ upstream làm số đo của DocIntel. Bật detector và recognizer, tắt tự xoay tài liệu, unwarp và orientation classifier để không tạo hệ tọa độ/preprocessing thứ hai. Dùng nguyên ảnh chuẩn hóa sẵn của pipeline và giữ cấu hình đối chứng cho #244.

## Recognizer và giới hạn tiếng Việt

[PP-OCRv5 multilingual](https://www.paddleocr.ai/v3.6.0/en/version3.x/algorithm/PP-OCRv5/PP-OCRv5_multi_languages.html) liệt kê `vi` trong nhóm Latin. Chọn thử `latin_PP-OCRv5_mobile_rec` tại [revision gốc](https://huggingface.co/PaddlePaddle/latin_PP-OCRv5_mobile_rec/tree/ab2cd5cc5fa6309be2e5acdfe66eca2c2c127d57), weights 7.965.915 bytes. Đây là ứng viên thí nghiệm có giới hạn, không cam kết đủ ký tự tiếng Việt.

Đã đọc `inference.yml` ở revision trên và kiểm tra `PostProcess.character_dict` bằng Unicode NFC. Tập kiểm gồm 12 nguyên âm tiếng Việt, cả chữ hoa/thường, 6 trạng thái thanh điệu và đ/Đ (146 ký tự). Chỉ 56/146 có mặt trong 836 lớp từ điển; toàn bộ U+1EA0–U+1EF9 vắng, không có combining marks. Vì decoder phụ thuộc lớp từ điển, không thêm ký tự bằng tay vào YAML vì không đổi được trọng số. [Upstream #16339](https://github.com/PaddlePaddle/PaddleOCR/issues/16339) cũng ghi nhận thiếu chữ Việt. Rủi ro mất dấu rất đáng kể trên seller_name và nhãn trích xuất.

Đối chiếu metadata các model khác: Latin v3 44/146 (rev `d90a4c51cd2c2a4cf1237426c220330bbe698198`); v6 small/medium 58/146, tiny 54/146 theo YAML gốc tại thời điểm khảo sát. [Upstream #18254](https://github.com/PaddlePaddle/PaddleOCR/issues/18254) ghi nhận vấn đề tương tự. Không tự mở rộng việc sang fine-tune hay engine ngoài phạm vi #237. Giữ ứng viên official v5 làm đối tượng thử có đối chứng và báo cáo đúng lỗi; nếu mục tiêu bắt buộc full dấu thì cần owner chốt tìm model khác (community checkpoint chưa xác minh artifact/lineage).

## Artifact nguồn và kiểm tra hash

Từ API metadata Hugging Face của tổ chức PaddlePaddle và truy xuất bytes cấu hình tại revision cố định. Hash weights là SHA-256 LFS công bố, chưa kiểm bytes weights tại bước khảo sát. Các hash JSON/YAML được tính trên bytes tải về ngày khảo sát. #239 phải tải đầy đủ ba file mỗi model và đối chiếu trước khi chạy, giữ ngoài Git.

| Model / file | Bytes | SHA-256 |
| --- | ---: | --- |
| det inference.json | 229777 | `05feef1acb00aa4cd7362b15f7f501fc4f99d7b1fa73c1c871e0c7b1504b0f5c` |
| det inference.yml | 903 | `98069072e1b6b37d727fd9d9f11725faa46d6ea0de012f2ed26caea011c37699` |
| det inference.pdiparams | 4692937 | `afa1820cb16c1fd0dad589d0f8b389139061c1ef6d68019685fd07be997dda5b` |
| rec inference.json | 217712 | `820b2ee8e5072de5156c3d55124c2b03c82ef278d59f453f857c0789bacb4da1` |
| rec inference.yml | 6817 | `0bbe984570f597af3638e50bdf2e8276f3ab26a61966096538b3b0d1849f5c84` |
| rec inference.pdiparams | 7965915 | `53cdc8b481a7394bb108f96d0fb3432b0a8f392e22c7d18f06dbb2d42b8b25f9` |

Dùng URL `https://huggingface.co/PaddlePaddle/<model>/resolve/<revision>/<file>` theo hai revision ở trên. Wheel Windows CPython 3.12 SHA-256 `324b5122cf3887dfbd15db17f36e2421ef923fd4569d26111bf1a21fe84d442b`; Python package wheel PaddleOCR 3.6.0 SHA-256 `76a03d260a2b5f7f3f1af017fbdc0cae3ccb2a538d40ba898a3a791711c34c33`; PaddleX 3.6.0 `521362e4f5d83e337912b969b30f7542105b836f06b8a078e6e3a37c4774d91e`. Nguồn [PyPI PaddleX](https://pypi.org/project/paddlex/3.6.0/).

## Nguồn và giấy phép

Mã [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR/blob/main/LICENSE) và [PaddlePaddle](https://github.com/PaddlePaddle/Paddle/blob/develop/LICENSE) công bố Apache-2.0. Cả hai model card phía trên ghi `apache-2.0` cho artifact; từ điển tích hợp trong `inference.yml` của đúng bản nhận dạng, không thay nguồn riêng. Không có giấy phép đặc biệt riêng cho từ điển được tìm thấy trong metadata bản công bố, giữ nguyên nguồn/hashes và attribution. Chưa audit tất cả dependencies hoặc quyền phân phối lại tập huấn luyện. Chỉ tải model phục vụ thử nghiệm nội bộ, không commit weights/không phân phối lại. #239 ghi licenses của packages đã khóa và hạn chế còn lại. Không gọi cloud job từ model card.

## Output và mapping dự kiến

[Tài liệu pipeline v3.6](https://www.paddleocr.ai/v3.6.0/en/version3.x/pipeline_usage/OCR.html) mô tả trường `rec_texts`, `rec_scores`, `rec_polys` và `rec_boxes`. Giữ list song song theo vị trí; kiểm độ dài, polygon hữu hạn, shape và bounds; chuyển polygon sang box bao trên frame processed rồi dùng `PreparedImage.source_box` để quy về ảnh nguồn. Một token/span cho một dòng mà engine thực trả, ID ổn định trong run; không bịa word box, split giả hoặc score cấp từ. Score nhận dạng là score cấp dòng, không phải xác suất đúng field đã calibrate. Nếu không có score thì null. Empty recognition hợp lệ cần khác lỗi cấu hình/model/IPC/deadline.

Extraction 5 trường hóa đơn giữ rule hiện có. Tesseract line tokens cấp từ có thể khác Paddle cấp dòng, do đó cần đối chiếu các ca nhãn và giá trị nằm chung dòng ở #241, không sửa rules âm thầm để nâng điểm. Giữ prediction/review tách riêng và explicit null. Chỉ adapter internal thay đổi; public contract phải đồng bộ nếu thật sự cần đổi.

## Offline và failure mode

Worker CPython 3.12 được gọi qua IPC cục bộ bằng tiến trình backend hiện tại, đường dẫn interpreter/model rõ ràng và timeout theo ngân sách pipeline. Không truyền ảnh qua URL, không dùng upload ngoài hệ thống. Tắt tự tải/check host ở runtime, truyền local `text_detection_model_dir` và `text_recognition_model_dir` vào constructor v3, tắt 3 module tùy chọn. Cần chặn outbound trong smoke test #239 và kiểm thực tế để xác nhận runtime không mở kết nối. Không coi flag hoặc cache ấm là bằng chứng offline.

Fail-closed khi thiếu runtime, dependency, file/sha sai hoặc lỗi khởi tạo/inference; giữ mã lỗi riêng phân biệt với ảnh không có chữ. Không fallback Tesseract, Gemini hoặc fixture. Model preparation là lệnh có chủ ý riêng, kiểm hash trước khi đặt vào thư mục runtime. Không ghi raw hóa đơn, token, secret hoặc stack có dữ liệu lên log. Worker không đọc expected/gold.

## Thiết kế thử nghiệm và dữ liệu

Main `6afe1880` có `HD04.png`, `HD09.png`, `HD10.png` dưới [data/gemini-invoices](../../../data/gemini-invoices/manifest.json); đây là mẫu synthetic từng dùng phát triển Google, không phải holdout. Thiếu HD01–03, HD05–08, cần chủ dự án cung cấp nguồn/quyền và hash, không thay bằng bản sao. Chỉ truy cập ảnh trong inference. Khóa outputs mới dùng expected để chấm 5 trường Local. Không tính CER toàn trang từ JSON field labels, chỉ tính khi có bản chép độc lập đúng đoạn. Báo cả lỗi/missing/abstention theo ảnh.

Cố định cùng bytes, preprocessing, rules và ngân sách, hai engine trên cùng máy. Tách cold init và warm inference, chạy tuần tự ít nhất ba lượt warm mỗi engine sau khi bộ mẫu được chốt; đo wall time, CPU và peak RAM gồm tiến trình con, disk size của runtime/model. Ghi mẫu số và thất bại. #246 kiểm nghiệm native riêng với PNG/JPEG/PDF, owner/run/revision/export, giữ Tesseract và Google mock regressions.

## Kết luận và bàn giao #239

Đề xuất cấu hình thử #238: CPython 3.12 x86-64, PaddlePaddle 3.3.1 CPU, PaddleOCR/PaddleX 3.6.0, PP-OCRv5 mobile detector + Latin recognizer ở hai revision khóa nêu trên, chỉ CPU, tắt orientation/unwarp, không default production. Ưu tiên reproducibility và kiểm chứng giới hạn từ điển trước khi đánh giá. Đây là quyết định thử nghiệm, không khẳng định model có chất lượng đủ cho tiếng Việt; đề nghị owner review rủi ro coverage 56/146. Nếu source official khác hoặc checkpoint community được chọn thì phải khảo sát giấy phép/dictionary/hashes riêng và không thay âm thầm sau khi đã thấy kết quả.

Kiểm đã thực hiện: metadata PyPI qua JSON API, truy vấn API model `?blobs=true`, tải config pinned JSON/YAML và tính SHA-256, đếm 146 ký tự NFC, `uv python list --only-installed`, kiểm Python backend bằng `uv run --project backend --locked python`, kiểm source và mẫu có sẵn từ Git. Chưa tải weights, chưa cài Paddle, chưa gọi OCR, chưa kiểm offline/native. Các việc đó là acceptance của #239–#247. Nghiệm thu #238 qua review tài liệu và đối chiếu URL/hash trên; cần xác nhận từ Tùng trước khi chọn chính thức cho sản phẩm.
