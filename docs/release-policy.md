# Phát hành Document Intelligence

Dùng SemVer theo backend trong `backend/pyproject.toml`. Tăng MAJOR khi phá tương thích, MINOR khi thêm tính năng và PATCH khi sửa lỗi tương thích. Dành v1.0.0 cho nghiệm thu cuối. Ghi riêng version OpenAPI, web, Android và schema dữ liệu. [CHANGELOG](../CHANGELOG.md) theo mốc tích hợp, [Releases](https://github.com/teamfuturetime/document-inteligence/releases) theo ngày công bố thật.

## Chọn commit

1. Fetch main và tags. Kiểm `git merge-base --is-ancestor SHA origin/main`, `git show SHA:backend/pyproject.toml`, OpenAPI sinh, package.json, Gradle và schema domain tại cùng SHA.
2. Tra `gh run list --commit SHA` và xem từng job. Với bản hiện hành cần Product checks, Android CI, checkout sạch, workflow native, session, browser, năm định dạng và xác minh Paddle trên môi trường hỗ trợ. [Quy trình kiểm thử](../README.md#kiểm-tra-trước-pr). Ghi rõ mock, synthetic, native và nguồn live đã có.
3. Đính kèm URL review, run, giới hạn và người đóng góp theo lịch sử Git. Với bản lịch sử, ghi **Retrospective release**, kiểm Product CI của mốc đó, không backdate và tắt Latest.

## Công bố khi được phép

Đối chiếu `git tag --list`, `git ls-remote --tags origin` và `gh release list`. Dừng nếu trùng. Tạo annotated tag bằng `git tag -a TAG SHA -m "Tiêu đề"`, kiểm `git rev-parse TAG^{}`, chỉ push `git push origin refs/tags/TAG`. Dùng `gh release create TAG --verify-tag --notes-file NOTES --latest=false` cho bản lịch sử.

Bản hiện hành cần PDF cài đặt, kịch bản demo và báo cáo thử nghiệm, ZIP ảnh và mẫu synthetic, SHA256SUMS.txt. Mở PDF, chạy `unzip -t` từng ZIP và `shasum -a 256 -c SHA256SUMS.txt` trước và sau tải. GitHub cung cấp mã nguồn. Không kèm APK, khóa, DB hay weights. Chỉ đặt Latest sau khi đạt các điều kiện trên. Nếu có lỗi, ghi cảnh báo và phát hành phiên bản sửa riêng, giữ nguyên tag cũ.
