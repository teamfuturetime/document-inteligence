import { useEffect, useState, useSyncExternalStore } from 'react';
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
  if (uncertain || !session || (session.mode !== 'local' && !session.user)) return null;
  return <Statistics key={revision} />;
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
  if (failed)
    return (
      <p className="subtle" role="status">
        Chưa tải được thống kê tài liệu.
      </p>
    );
  if (!insights) return null;
  return (
    <section className="insight-grid" aria-label="Thống kê tài liệu">
      {cards.map(([key, label, icon, tone]) => (
        <article key={key} className="insight-card" data-tone={tone}>
          <div className="insight-card-header">
            <span className="insight-card-icon" aria-hidden="true">
              <Icon name={icon} size={18} />
            </span>
            <span className="insight-card-label">{label}</span>
          </div>
          <strong>{insights[key] ?? '—'}</strong>
        </article>
      ))}
    </section>
  );
}
