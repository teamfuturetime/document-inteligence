# Android Google/v2 acceptance — #227

Owner Trí/congtri2103, reviewer Tuấn/tuanqtb123-creator, parent #217/#100.
Người dùng chọn **chỉ mô phỏng Google** và giữ phần UI #220/#221/#223/#224/#225
cho Tuấn. Không lấy credentials demo làm quyền gọi Google live hoặc sửa dữ liệu
server thật. Không dùng web evidence thay Android.

## Các lớp bằng chứng

| Lớp | Ý nghĩa |
| --- | --- |
| JVM | Pure DTO/mapping/admission và controlled state machine; không Android network |
| Controlled Android | Android codec/Compose/HttpURLConnection doubles và Activity recreation |
| Native protocol | Android TCP/session/CSRF/API/SQLite thật; provider boundary mô phỏng |
| Google/OCR live | Không chạy theo lựa chọn người dùng; không có benchmark accuracy |
| Full product UI | Chờ UI #220/#221/#223/#224/#225; chưa nghiệm thu toàn luồng |

Fixture `backend/tests/android_google_server.py` chỉ bind loopback, runtime mới,
bắt buộc `--controlled-google`. Dùng auth/session/SQLite thật từ fixture hiện hành;
không có route test trong production app. Chỉ nhận đúng ba PNG synthetic của repo.
`gemini.generate` bị patch trong toàn lifespan, không có nhánh fallback tới network.

**Response được chọn bằng test control HD04/HD09/HD10, không phải OCR ảnh.** Nội dung
cố định trong `controlled_payload`, không đọc expected/gold. Dùng các shape 1.5,
thuế cộng ngoài/giảm toàn đơn và hai mã trùng để kiểm transport/mapping. Những số
đó không phải chất lượng nhận dạng hoặc kết quả so khớp mẫu thật.

## Chạy độc lập

Pin source/app/backend và dùng toolchain theo [Android README](../../android/README.md).
Runtime mới nằm ngoài Git; không tái sử dụng DB người dùng.

```sh
PYTHONPATH=backend/src:pipeline/src:backend/tests python backend/tests/android_google_server.py \
  --runtime /tmp/docintel-google227-fresh --port 18187 --controlled-google
```

Build debug và test APK. Cài trên emulator dành riêng, API/ABI ghi vào packet.
Preload chỉ `data/gemini-invoices/images/HD04.png`, `HD09.png`, `HD10.png` vào
`cache/google227/` của app test target bằng adb push tới thư mục tạm rồi run-as cp;
xóa bản tạm sau copy. Kiểm hash theo manifest của ba ảnh, không đọc expected.
Đây là tiền nạp input test, không phải kiểm Photo Picker/ContentResolver.

```sh
adb -s <task-serial> shell am instrument -w -r \
  -e googleProofBaseUrl http://10.0.2.2:18187 \
  -e class vn.edu.docintel.android.google.NativeGoogleProtocolTest \
  vn.edu.docintel.android.test/vn.edu.docintel.android.acceptance.AcceptanceTestRunner
```

Test 1 đọc ba PNG, tạo explicit consent test, POST202/poll bounded; kiểm decimal,
external tax/global discount, row_id riêng/mã trùng/0 và read-only gate v2. Từng mã
HD10 phải là `DocumentValue.Text("001")` trước khi kiểm hai mã trùng nhau; kiểm lại
cả hai mã sau fresh authorized reprocess/CAS và kiểm beta không đọc tài liệu alpha.
Test 2 mô phỏng fallback thành công, cả hai thất bại và blocked; đối chiếu actual
metadata/error, không suy thành công từ tên model. Test 3 là negative control qua
HTTP/auth/SQLite: chọn riêng HD10 với `missing-codes` (`null,null`) hoặc `wrong-codes`
(`999,999`), xác nhận hai mã vẫn bằng nhau nhưng oracle `001` phải ném AssertionError.
Các mode lỗi này chỉ có trong test app và bị từ chối với HD04/HD09. Không coi response
cố ý sai là dữ liệu đạt nghiệm thu. Backend pytest đối chiếu cả raw/normalized code
và result_json persisted trong SQLite.

Suite mới 3 ca trên runtime sạch có 9 POST/9 accepted,18 GET,11 simulated calls:
6 uploads của suite gốc,2 uploads mutation và1 reprocess. Hai native cases ban đầu
có counters7/14/9 là evidence lịch sử riêng; không cộng mutation probe thành ca PASS.
Endpoint stats chỉ giữ counters,
không chứa cookie/CSRF/dữ liệu hóa đơn. Server xử lý queue sau authenticated GET,
không có background worker hoặc inference trong fixture.

## Matrix phải hoàn tất trước khi nghiệm thu UI

| Ca | Nguồn kiểm hiện có | Phần còn chờ |
| --- | --- | --- |
| Google-ready, không Tesseract | #218 provider/admission + fixture | Ghép hiển thị #221 |
| Quyền dùng mẫu và consent đúng ảnh | #222 controlled scope/revoke/key tests | Picker/provider/consent UI #221 |
| Raw bytes →202→đúng document/run GET | NativeGoogleProtocolTest | Ghép nút gửi #221 |
| HD04 quantity1.5, HD09 thuế/giảm, HD10 mã trùng/0 | Fixed-response protocol/mapping | Không phải OCR; full display #220 |
| Sửa/xóa/thêm/đổi thứ tự →save→reload→confirm | #219 mapping + chốt v2 | Editor/CAS UI #223/#224 |
| Export canonical bytes và readback | V1 verifier giữ nguyên | V2 verification/DocumentsUI #225 |
| Fallback/cả hai lỗi/blocked | Native protocol mô phỏng + #226 metadata | Không live Google |
| 401/403/409/413/422/429/503, lost ACK/double tap | #222 controlled transport; #226 state/recovery | Full UI paths sau ghép |
| Owner, cancellation, CAS, draft/revision | #226 Local native controlled-completion suite; Google protocol404 | Full integrated Google editor lifecycle |
| V1 invoice/application | JVM/reader regression; Local reprocess protocol | Full v1 OCR acceptance chưa chạy lại |
| API24/physical/release | Chưa chạy trong đợt này | Theo scope/gate riêng |

Sau khi Tuấn ghép các UI, dùng cùng candidate SHA hoặc đối chiếu delta, chạy system
picker →consent→202→đối chiếu→edit/delete→save→reload→confirm→DocumentsUI export và
đọc lại bytes trên ba mẫu. Khi chỉ mô phỏng, vẫn phải ghi rõ response-controlled.
Không ghi PASS cho ca chưa chạy, không đóng #100/#227 từ protocol packet này.

[Kết quả đợt này](../reports/android-google-227-2026-12-20.md).
