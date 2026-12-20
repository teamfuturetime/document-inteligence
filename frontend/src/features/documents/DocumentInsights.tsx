import { useEffect, useState, useSyncExternalStore } from 'react';
import { StatusPill } from '../../components/StatusPill';
import { Icon } from '../../components/Icon';
import { getSessionSnapshot, subscribeSession } from '../../lib/session';
import { request, type ProductInsights } from './api';

const cards = [
  ['documents', 'Tài liệu', 'document', 'accent'],
  ['completed_runs', 'Lần xử lý thành công', 'layers', 'info'],
  ['confirmed_documents', 'Tài liệu đã xác nhận', 'check', 'success'],
  ['corrected_fields', 'Trường đã sửa', 'sparkles', 'warning'],
] as const;

export function DocumentInsights() {
  const { session, uncertain, revision } = useSyncExternalStore(
    subscribeSession,
    getSessionSnapshot,
  );
  const canRead = !uncertain && !!session && (session.mode === 'local' || !!session.user);
  return <Statistics key={revision} canRead={canRead} />;
}

type Counts = Pick<ProductInsights, (typeof cards)[number][0]>;
const format = new Intl.NumberFormat('vi-VN');

// A local illustration only. The four counters advance at different rates.
function simulatedCounts(tick: number): Counts {
  return {
    documents: Math.floor(tick / 3),
    completed_runs: Math.floor(Math.max(0, tick - 2) / 3),
    confirmed_documents: Math.floor(Math.max(0, tick - 5) / 4),
    corrected_fields: Math.floor(Math.max(0, tick - 4) / 2),
  };
}

function Statistics({ canRead }: { canRead: boolean }) {
  const [personal, setPersonal] = useState(false);
  const [paused, setPaused] = useState(
    () => window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false,
  );
  const [tick, setTick] = useState(() => (paused ? 30 : 0));
  const showPersonal = canRead && personal;
  useEffect(() => {
    if (paused || showPersonal) return;
    const timer = window.setInterval(() => {
      if (!document.hidden) setTick((previous) => previous + 1);
    }, 300);
    return () => window.clearInterval(timer);
  }, [paused, showPersonal]);

  const [insights, setInsights] = useState<ProductInsights | null>(null);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    if (!canRead) return;
    const controller = new AbortController();
    request<ProductInsights>('/insights', { signal: controller.signal })
      .then((value) => {
        if (!controller.signal.aborted) setInsights(value);
      })
      .catch(() => {
        if (!controller.signal.aborted) setFailed(true);
      });
    return () => controller.abort();
  }, [canRead]);

  const counts = showPersonal ? insights : simulatedCounts(tick);
  return (
    <section
      className="section intro-insights"
      aria-label={canRead ? 'Thống kê tài liệu' : 'Mô phỏng xử lý tài liệu'}
    >
      <div className="section-heading">
        <div className="insight-title">
          <h2>{showPersonal ? 'Tài liệu của bạn' : 'Hoạt động xử lý'}</h2>
          {!showPersonal && (
            <StatusPill tone="info" dot={!paused}>
              Mô phỏng
            </StatusPill>
          )}
        </div>
        <div className="insight-controls">
          {!showPersonal && (
            <button type="button" onClick={() => setPaused((value) => !value)}>
              {paused ? 'Tiếp tục' : 'Tạm dừng'}
            </button>
          )}
          {canRead && (
            <button
              type="button"
              className="text-button"
              onClick={() => setPersonal((value) => !value)}
            >
              {showPersonal ? 'Xem mô phỏng' : 'Xem số liệu thật'}
            </button>
          )}
        </div>
      </div>
      {counts ? (
        <div className="insight-grid" data-running={!showPersonal && !paused}>
          {cards.map(([key, label, icon, tone]) => (
            <article key={key} className="insight-card" data-tone={tone}>
              <div className="insight-card-header">
                <span className="insight-card-icon" aria-hidden="true">
                  <Icon name={icon} size={18} />
                </span>
                <span className="insight-card-label">{label}</span>
              </div>
              <strong>
                <span key={counts[key]}>
                  {counts[key] == null ? '—' : format.format(counts[key])}
                </span>
              </strong>
            </article>
          ))}
        </div>
      ) : (
        <p className="subtle" role="status">
          {failed ? 'Chưa tải được thống kê tài liệu.' : 'Đang tải thống kê…'}
        </p>
      )}
    </section>
  );
}
