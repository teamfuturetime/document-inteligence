import type { Capabilities } from '../lib/api';
import { Button } from '../components/Button';
import { Icon } from '../components/Icon';
export function Introduction({
  onStart,
}: {
  onStart: () => void;
  onDemo: () => void;
  capabilities: Capabilities | null;
}) {
  return (
    <>
      <section className="intro-hero">
        <div className="intro-copy">
          <p className="eyebrow">Document Intelligence · AI-02</p>
          <h1>OCR cho tài liệu tiếng Việt.</h1>
          <p className="lead">
            Từ hóa đơn và đơn đề nghị đến dữ liệu có cấu trúc. Đối chiếu ảnh, sửa kết quả và xác
            nhận trước khi xuất.
          </p>
          <Button variant="primary" onClick={onStart}>
            Bắt đầu xử lý tài liệu <Icon name="arrow" />
          </Button>
          <p className="intro-footnote">
            Một trang · PNG, JPEG hoặc PDF · dữ liệu synthetic/sample
          </p>
        </div>
        <div className="hero-preview">
          <Icon name="document" size={64} />
          <h2>Đối chiếu trước khi xác nhận</h2>
          <p>Hóa đơn 5 trường · đơn đề nghị 7 trường.</p>
        </div>
      </section>
      <section className="section intro-status">
        <h2>Trạng thái hiện tại</h2>
        <p>OCR Tesseract, lưu SQLite, review và xuất JSON từ bản đã xác nhận.</p>
      </section>
      <section className="section intro-journey">
        <h2>Mỗi bước đều có thể kiểm tra</h2>
        <ol>
          <li>Tải tài liệu</li>
          <li>Nhận dạng</li>
          <li>Đối chiếu và sửa</li>
          <li>Xác nhận và xuất</li>
        </ol>
      </section>
      <section className="section intro-samples">
        <h2>Mẫu minh họa</h2>
        <p>Chỉ sử dụng dữ liệu synthetic/sample có nguồn gốc rõ.</p>
      </section>
    </>
  );
}
