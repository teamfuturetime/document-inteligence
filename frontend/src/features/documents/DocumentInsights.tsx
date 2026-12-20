import { useEffect, useState, useSyncExternalStore } from 'react';
import { StatusPill } from '../../components/StatusPill';
import { Icon } from '../../components/Icon';
import { getSessionSnapshot, subscribeSession } from '../../lib/session';
import { request, type ProductInsights } from './api';

import { advanceCounts, initialCounts } from '../illustrativeCounts';

const cards = [
  ['uploaded', 'Tài liệu đã tải lên', 'upload', 'accent'],
  ['processed', 'Tài liệu xử lý thành công', 'layers', 'info'],
  ['confirmed', 'Tài liệu đã xác nhận', 'check', 'success'],
  ['exported', 'Tệp đã xuất', 'document', 'warning'],
] as const;

const personalCards = [
  ['documents', 'Tài liệu'],
  ['completed_runs', 'Lần xử lý thành công'],
  ['confirmed_documents', 'Tài liệu đã xác nhận'],
  ['corrected_fields', 'Trường đã sửa'],
] as const;

export function DocumentInsights() {
  const { session, uncertain, revision } = useSyncExternalStore(
    subscribeSession,
    getSessionSnapshot,
  );
  const canRead = !uncertain && !!session && (session.mode === 'local' || !!session.user);
  return (
    <section
      className="section intro-insights"
      aria-label={canRead ? 'Thống kê tài liệu' : 'Hoạt động xử lý'}
    >
      <Illustration />
      {canRead && <Statistics key={revision} />}
    </section>
  );
}

const format = new Intl.NumberFormat('vi-VN');

function Illustration() {
  const [counts, setCounts] = useState(initialCounts);
  const [paused, setPaused] = useState(
    () => window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false,
  );
  useEffect(() => {
    if (paused) return;
    let timer: number;
    function schedule() {
      timer = window.setTimeout(
        () => {
          if (!document.hidden) {
            const [key] = cards[Math.floor(Math.random() * cards.length)];
            const increment = Math.random() < 0.75 ? 1 : 2;
            setCounts((previous) => advanceCounts(previous, key, increment));
          }
          schedule();
        },
        850 + Math.random() * 2150,
      );
    }
    schedule();
    return () => window.clearTimeout(timer);
  }, [paused]);
  return (
    <>
      <div className="section-heading">
        <div className="insight-title">
          <h2>Hoạt động xử lý</h2>
          <StatusPill tone="neutral">Số liệu minh họa</StatusPill>
        </div>
        <button
          type="button"
          className="text-button insight-motion"
          aria-label={paused ? 'Tiếp tục hiệu ứng đếm' : 'Tạm dừng hiệu ứng đếm'}
          title={paused ? 'Tiếp tục' : 'Tạm dừng'}
          onClick={() => setPaused((value) => !value)}
        >
          <svg width="16" height="16" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
            <path d={paused ? 'M4 2L14 8L4 14Z' : 'M3 2H6V14H3ZM10 2H13V14H10Z'} />
          </svg>
        </button>
      </div>
      <div className="insight-grid" data-running={!paused}>
        {cards.map(([key, label, icon, tone]) => (
          <article key={key} className="insight-card" data-tone={tone}>
            <div className="insight-card-header">
              <span className="insight-card-icon" aria-hidden="true">
                <Icon name={icon} size={18} />
              </span>
              <span className="insight-card-label">{label}</span>
            </div>
            <strong>
              <span key={counts[key]}>{format.format(counts[key])}</span>
            </strong>
          </article>
        ))}
      </div>
    </>
  );
}

function Statistics() {
  const [insights, setInsights] = useState<ProductInsights | null>(null);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    const controller = new AbortController();
    request<ProductInsights>('/insights', { signal: controller.signal })
      .then((value) => {
        if (!controller.signal.aborted) setInsights(value);
      })
      .catch(() => {
        if (!controller.signal.aborted) setFailed(true);
      });
    return () => controller.abort();
  }, []);

  return (
    <details className="personal-insights">
      <summary>Thống kê của bạn</summary>
      {insights ? (
        <dl>
          {personalCards.map(([key, label]) => (
            <div key={key}>
              <dt>{label}</dt>
              <dd>{insights[key] == null ? '—' : format.format(insights[key])}</dd>
            </div>
          ))}
        </dl>
      ) : (
        <p className="subtle" role="status">
          {failed ? 'Chưa tải được thống kê tài liệu.' : 'Đang tải thống kê…'}
        </p>
      )}
    </details>
  );
}
