import { DocumentInsights } from './documents/DocumentInsights';
import type { useLiveReadiness } from '../lib/readiness';
import type { Capabilities } from '../lib/api';
import { Button } from '../components/Button';
import { StatusPill } from '../components/StatusPill';
import { Icon } from '../components/Icon';
export function Introduction({
  onStart,
  onDemo,
  capabilities,
  connectionStatus,
}: {
  onStart: () => void;
  onDemo: () => void;
  capabilities: Capabilities | null;
  connectionStatus: ReturnType<typeof useLiveReadiness>['status'];
}) {
  const readinessTone =
    connectionStatus === 'ready' && (capabilities?.ocr_ready || capabilities?.gemini_model)
      ? 'success'
      : 'warning';
  const readinessLabel =
    connectionStatus === 'reconnecting'
      ? 'Đang kết nối lại OCR'
      : readinessTone === 'success'
        ? 'OCR sẵn sàng'
        : 'OCR chưa sẵn sàng';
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
          <div className="hero-actions">
            <Button variant="primary" onClick={onStart}>
              Bắt đầu xử lý tài liệu <Icon name="arrow" />
            </Button>
          </div>
          <p className="intro-footnote">
            Một trang · PNG, JPEG hoặc PDF · dữ liệu synthetic/sample
          </p>
        </div>
        <div className="hero-preview">
          <div className="hero-preview-heading">
            <span className="hero-preview-title">
              <Icon name="document" size={16} />
              <span>Hóa đơn mẫu</span>
            </span>
            <div className="hero-preview-pills">
              <span className="hero-meta-pill preview-page">1 trang</span>
              <span className="hero-meta-pill">8 mặt hàng</span>
            </div>
          </div>
          <div className="hero-paper-frame">
            <div className="hero-paper">
              <img
                src="/samples/invoice-may-mart.webp"
                width={1254}
                height={1254}
                alt="Hóa đơn giả lập Mây Mart gồm 8 mặt hàng, tổng 500.000 đồng"
                fetchPriority="high"
                decoding="async"
              />
            </div>
          </div>
        </div>
      </section>
      {connectionStatus === 'ready' && <DocumentInsights />}
      <section className="section intro-status">
        <div className="section-heading">
          <div>
            <p className="eyebrow">Hệ thống trên máy của bạn</p>
            <h2>Trạng thái hiện tại</h2>
          </div>
          <StatusPill dot tone={readinessTone}>
            {readinessLabel}
          </StatusPill>
        </div>
        <div className="intro-capabilities">
          <article>
            <span className="capability-icon" aria-hidden="true">
              <Icon name="document" />
            </span>
            <h3>Nhận dạng tài liệu</h3>
            <p>Đọc ảnh hoặc PDF một trang bằng OCR đã cấu hình. Kết quả luôn cần được đối chiếu.</p>
          </article>
          <article>
            <span className="capability-icon" aria-hidden="true">
              <Icon name="eye" />
            </span>
            <h3>Kiểm tra từng trường</h3>
            <p>Ảnh nguồn, vùng bằng chứng và bản chỉnh sửa được trình bày cùng nhau.</p>
          </article>
          <article>
            <span className="capability-icon" aria-hidden="true">
              <Icon name="lock" />
            </span>
            <h3>Bản lưu có xác nhận</h3>
            <p>JSON được xuất từ bản xác nhận trên máy chủ, giữ nguyên mã tài liệu và revision.</p>
          </article>
        </div>
        <div className="intro-readiness-strip" data-tone={readinessTone}>
          <span className="readiness-indicator" aria-hidden="true" />
          <p className="subtle">
            {!capabilities
              ? 'Đang kiểm tra kết nối…'
              : readinessTone === 'success'
                ? 'Bạn có thể tải tài liệu lên để xử lý.'
                : 'Vui lòng thử lại sau.'}
          </p>
        </div>
      </section>
      <section className="section intro-journey">
        <p className="eyebrow">Một luồng làm việc rõ ràng</p>
        <h2>Từ ảnh nguồn đến bản đã kiểm tra</h2>
        <ol>
          {[
            { title: 'Tải tài liệu', text: 'Chọn ảnh/PDF và xác nhận nguồn dữ liệu hợp lệ.' },
            { title: 'Nhận dạng', text: 'Theo dõi trạng thái xử lý từ backend.' },
            { title: 'Đối chiếu và sửa', text: 'Kiểm tra ảnh, sửa từng trường và lưu nháp.' },
            { title: 'Xác nhận và xuất', text: 'Xác nhận bản lưu hợp lệ trước khi tải JSON.' },
          ].map((step, index) => (
            <li key={step.title}>
              <div className="step-header">
                <span className="step-number">{String(index + 1).padStart(2, '0')}</span>
                {index < 3 && <span className="step-connector" aria-hidden="true" />}
              </div>
              <h3>{step.title}</h3>
              <p>{step.text}</p>
            </li>
          ))}
        </ol>
        <p className="subtle">
          Confidence là heuristic chưa hiệu chỉnh; validation hợp lệ chưa chứng minh dữ liệu khớp
          ảnh.
        </p>
      </section>
      {capabilities?.provider_mode === 'fixture' && (
        <section className="section intro-samples">
          <div>
            <p className="eyebrow">Làm quen với các trường dữ liệu</p>
            <h2>Mẫu minh họa có nguồn gốc rõ</h2>
            <p>
              Khám phá giao diện bằng ảnh và dự đoán synthetic. Mẫu có lỗi chủ ý để kiểm tra UI;
              không phải phép đo chất lượng AI.
            </p>
            <Button onClick={onDemo}>
              Xem mẫu minh họa <Icon name="arrow" />
            </Button>
          </div>
          <div className="scope-note">
            <strong>Phạm vi hiện hành</strong>
            <p>
              Hóa đơn và đơn đề nghị 7 trường, một trang đánh máy. Chưa hỗ trợ chữ viết tay hoặc
              triển khai công khai.
            </p>
            <span className="subtle">
              Các định dạng xuất bổ sung được triển khai theo từng issue; giao diện hiện chỉ cung
              cấp JSON đã xác nhận.
            </span>
          </div>
        </section>
      )}
    </>
  );
}
