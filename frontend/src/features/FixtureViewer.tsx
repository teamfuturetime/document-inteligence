import { useEffect, useState } from 'react';
import { Button } from '../components/Button';
import { Icon } from '../components/Icon';
import { Notice } from '../components/Notice';
import { StatusPill } from '../components/StatusPill';
import { getJson } from '../lib/api';
import type { Capabilities, FieldId, FixtureCatalog, FixtureView } from '../lib/api';

const labels: Record<FieldId, string> = {
  full_name: 'Họ và tên',
  student_id: 'Mã sinh viên',
  date_of_birth: 'Ngày sinh',
  class_name: 'Lớp',
  faculty: 'Khoa',
  request_content: 'Nội dung đề nghị',
  request_date: 'Ngày làm đơn',
};

export function FixtureViewer({ mode }: { mode: Capabilities['provider_mode'] }) {
  const [catalog, setCatalog] = useState<string[]>([]);
  const [sample, setSample] = useState('');
  const [view, setView] = useState<FixtureView | null>(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [active, setActive] = useState<FieldId>('full_name');
  useEffect(() => {
    if (mode !== 'fixture') return;
    const controller = new AbortController();
    setError('');
    getJson<FixtureCatalog>('/fixtures', controller.signal)
      .then((result) => {
        setCatalog(result.sample_ids);
        setSample((old) => (result.sample_ids.includes(old) ? old : (result.sample_ids[0] ?? '')));
      })
      .catch((reason: Error) => {
        if (!controller.signal.aborted) setError(reason.message);
      });
    return () => controller.abort();
  }, [mode, attempt]);
  useEffect(() => {
    if (!sample) return;
    const controller = new AbortController();
    setLoading(true);
    setError('');
    setView(null);
    getJson<FixtureView>(`/fixtures/${encodeURIComponent(sample)}`, controller.signal)
      .then((result) => {
        if (!controller.signal.aborted) {
          setView(result);
          setActive(result.run.fields[0]?.field_id ?? 'full_name');
        }
      })
      .catch((reason: Error) => {
        if (!controller.signal.aborted) setError(reason.message);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [sample, attempt]);
  if (mode !== 'fixture')
    return (
      <Notice message="Chế độ fixture chưa bật. Cấu hình DOCINTEL_PROVIDER_MODE=fixture để xem mẫu. Chọn Xử lý tài liệu để sử dụng OCR thật khi provider sẵn sàng." />
    );
  return (
    <SamplePreview
      view={view}
      active={active}
      setActive={setActive}
      controls={
        <>
          {error && <Notice message={error} retry={() => setAttempt(attempt + 1)} />}
          <div className="sample-picker">
            <label htmlFor="sample">Chọn mẫu</label>
            <select
              id="sample"
              value={sample}
              onChange={(event) => setSample(event.target.value)}
              disabled={!catalog.length}
            >
              {catalog.map((id) => (
                <option key={id} value={id}>
                  {id}
                </option>
              ))}
            </select>
          </div>

          {loading && (
            <p className="sample-status" role="status">
              Đang tải mẫu minh họa…
            </p>
          )}
          {!loading && !error && !catalog.length && (
            <p className="sample-status" role="status">
              Chưa có mẫu minh họa.
            </p>
          )}
        </>
      }
    />
  );
}

export function SamplePreview({
  view,
  active,
  setActive,
  controls,
}: {
  view: FixtureView | null;
  active: FieldId;
  setActive: (id: FieldId) => void;
  controls?: React.ReactNode;
}) {
  const sample = view?.sample_id;
  const activePrediction = view?.run.fields.find((field) => field.field_id === active);
  const spans =
    view?.run.spans.filter((span) => activePrediction?.evidence_span_ids?.includes(span.span_id)) ??
    [];
  const stageWidth = view?.run.spans[0]?.image_width ?? 1100;
  const stageHeight = view?.run.spans[0]?.image_height ?? 1400;
  return (
    <>
      <div className="fixture-banner sample-banner">
        <div className="sample-banner-head">
          <span className="sample-banner-title">
            <Icon name="sample" size={18} />
            <strong>Mẫu giả lập — chưa chạy OCR</strong>
          </span>
          <StatusPill tone="info">SYNTHETIC · CHỈ ĐỌC</StatusPill>
        </div>
        <p>Đây là tài liệu giả lập, chỉ dùng để xem cách đối chiếu. Một số dự đoán sai có chủ ý.</p>
      </div>
      <div className="sample-toolbar">
        {controls}
        <div className="sample-toolbar-meta">
          {view && (
            <StatusPill tone="info" dot>
              Đang soi: {labels[active]}
            </StatusPill>
          )}
          <span className="subtle">Bấm vào trường để xem bằng chứng giả lập.</span>
        </div>
      </div>
      {view && (
        <div className="review-grid">
          <article className="source-panel sample-source-panel">
            <div className="panel-heading">
              <h2>
                <Icon name="fileImage" /> Ảnh nguồn
              </h2>
              <StatusPill tone="info">SYNTHETIC</StatusPill>
            </div>
            <div className="evidence-spotlight" aria-live="polite">
              <span className="evidence-spotlight-swatch" aria-hidden="true" />
              <div className="evidence-spotlight-body">
                <div>
                  <strong>{labels[active]}</strong>
                  <span className="subtle">
                    {' '}
                    ·{' '}
                    {spans.length > 0 ? `${spans.length} vùng tọa độ` : 'Không có vùng bằng chứng'}
                  </span>
                </div>
                {spans[0]?.text ? <small>Văn bản vùng: “{spans[0].text}”</small> : null}
              </div>
            </div>
            <div className="image-stage">
              <img src={view.image_url} alt={`Đơn đề nghị giả lập ${sample}; thông tin hư cấu`} />
              <svg
                viewBox={`0 0 ${stageWidth} ${stageHeight}`}
                aria-label="Vùng bằng chứng của trường đang chọn"
                role="img"
              >
                {spans.map(
                  (span) =>
                    span.polygon && (
                      <polygon
                        key={span.span_id}
                        className="evidence-polygon"
                        points={span.polygon.map((point) => `${point.x},${point.y}`).join(' ')}
                      />
                    ),
                )}
              </svg>
            </div>
            <p className="subtle sample-source-footnote">
              Trang 1 · Vùng được đánh dấu tương ứng với trường đang chọn.
            </p>
          </article>
          <article className="fields-panel">
            <div className="panel-heading">
              <h2>
                <Icon name="sample" /> Dự đoán máy giả lập
              </h2>
              <StatusPill tone="neutral">
                <Icon name="lock" size={14} /> CHỈ XEM
              </StatusPill>
            </div>
            <p className="subtle">Chọn một trường để xem vị trí trên ảnh gốc.</p>
            <div className="field-list">
              {view.run.fields.map((field) => {
                const issues = view.validation_issues.filter(
                  (issue) => issue.field_path === field.field_id,
                );
                const isActive = active === field.field_id;
                return (
                  <div key={field.field_id} className={`field-row ${isActive ? 'active' : ''}`}>
                    <div className="field-row-header">
                      <label htmlFor={field.field_id}>{labels[field.field_id]}</label>
                      {isActive && <span className="field-active-badge">Đang chọn</span>}
                    </div>
                    <div className="field-value">
                      {field.field_id === 'request_content' ? (
                        <textarea
                          id={field.field_id}
                          readOnly
                          value={field.normalized_value ?? ''}
                          onFocus={() => setActive(field.field_id)}
                          onClick={() => setActive(field.field_id)}
                          aria-describedby={`${field.field_id}-status`}
                        />
                      ) : (
                        <input
                          id={field.field_id}
                          readOnly
                          value={field.normalized_value ?? ''}
                          onFocus={() => setActive(field.field_id)}
                          onClick={() => setActive(field.field_id)}
                          aria-describedby={`${field.field_id}-status`}
                        />
                      )}
                      <button
                        type="button"
                        className="evidence-button"
                        aria-label={`Xem bằng chứng: ${labels[field.field_id]}`}
                        aria-pressed={isActive}
                        onClick={() => setActive(field.field_id)}
                      >
                        <Icon name="eye" size={16} />
                      </button>
                    </div>
                    <small id={`${field.field_id}-status`}>
                      {field.observation === 'found'
                        ? 'Có giá trị'
                        : field.observation === 'unreadable'
                          ? 'Không đọc được'
                          : 'Chưa tìm thấy'}{' '}
                      ·{' '}
                      {field.evidence_status === 'available'
                        ? 'Có bằng chứng giả lập'
                        : 'Không có bằng chứng'}{' '}
                      · Chưa review
                    </small>
                    {issues.map((issue) => (
                      <p className="field-error" key={issue.code}>
                        {issue.message}
                      </p>
                    ))}
                  </div>
                );
              })}
            </div>
            <div className="demo-actions">
              <div className="demo-actions-buttons">
                <Button disabled>Lưu nháp</Button>
                <Button disabled>Xác nhận</Button>
                <Button disabled>Xuất JSON</Button>
              </div>
              <p className="demo-readonly-note">
                <Icon name="lock" size={14} />
                <span>Bạn có thể lưu, xác nhận và xuất tệp khi xử lý tài liệu của mình.</span>
              </p>
            </div>
          </article>
        </div>
      )}
    </>
  );
}
