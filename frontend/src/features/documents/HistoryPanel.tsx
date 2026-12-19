import { Icon } from '../../components/Icon';
import { StatusPill, statusTone } from '../../components/StatusPill';
import { useEffect, useState } from 'react';
import { request, statusLabels } from './api';
import type { DocumentDetail, DocumentHistory } from './api';

const actions: Record<string, string> = {
  uploaded: 'Tải tài liệu',
  processed: 'Đã xử lý AI',
  review_saved: 'Lưu nháp',
  confirmed: 'Xác nhận',
  exported: 'Xuất JSON',
  interrupted: 'Xử lý bị gián đoạn',
  processing_failed: 'Xử lý thất bại',
  reprocess_requested: 'Yêu cầu xử lý lại',
};

function eventTone(action: string): 'success' | 'warning' | 'danger' | 'info' {
  if (action === 'confirmed' || action === 'exported' || action === 'processed') {
    return 'success';
  }
  if (action === 'interrupted') return 'warning';
  if (action === 'processing_failed') return 'danger';
  return 'info';
}

export function HistoryPanel({
  document,
  onSelectRun,
}: {
  document: DocumentDetail;
  onSelectRun: (run: string) => void;
}) {
  const [history, setHistory] = useState<DocumentHistory | null>(null);
  const [error, setError] = useState('');
  useEffect(() => {
    const controller = new AbortController();
    request<DocumentHistory>(`/documents/${document.document_id}/history`, {
      signal: controller.signal,
    })
      .then(setHistory)
      .catch((reason: Error) => {
        if (!controller.signal.aborted) setError(reason.message);
      });
    return () => controller.abort();
  }, [document]);
  return (
    <details
      className="history-panel"
      data-view-state={document.is_latest_run ? 'latest' : 'archived'}
      onToggle={(event) => {
        if (event.currentTarget.open) {
          setError('');
          void request<DocumentHistory>(`/documents/${document.document_id}/history`)
            .then(setHistory)
            .catch((reason: Error) => setError(reason.message));
        }
      }}
    >
      <summary>
        <Icon name="history" /> <span>Lịch sử xử lý và thay đổi</span>
        <Icon name="chevronDown" size={16} className="history-chevron" />
      </summary>
      {error && <p role="alert">{error}</p>}
      {history && (
        <>
          {!document.is_latest_run && (
            <p className="history-readonly">
              <Icon name="lock" size={16} /> Đang đối chiếu một lần xử lý cũ; mở lần mới nhất để
              chỉnh sửa.
            </p>
          )}
          <div className="table-scroll">
            <table aria-label="Các lần xử lý của tài liệu">
              <thead>
                <tr>
                  <th>Lần xử lý</th>
                  <th>Trạng thái</th>
                  <th>Thời gian</th>
                  <th>Xem</th>
                </tr>
              </thead>
              <tbody>
                {history.runs.map((run) => (
                  <tr key={run.run_id} data-current-run={run.run_id === document.run.run_id}>
                    <td>
                      <code>{run.run_id.slice(0, 10)}</code>
                      <div>
                        {run.metadata?.provider === 'gemini' ? String(run.metadata.model) : 'Local'}
                        {run.metadata?.primary_error ? ' · Dự phòng' : ''}
                      </div>
                      {run.run_id === document.latest_run_id ? ' · mới nhất' : ''}
                    </td>
                    <td>
                      <StatusPill tone={statusTone(run.status)} dot>
                        {statusLabels[run.status]}
                      </StatusPill>
                    </td>
                    <td>{new Date(run.created_at).toLocaleString('vi-VN')}</td>
                    <td>
                      <button
                        disabled={run.run_id === document.run.run_id}
                        onClick={() => onSelectRun(run.run_id)}
                      >
                        Xem bản này
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {history.events.length > 0 ? (
            <ol className="event-list" aria-label="Dòng thời gian sự kiện">
              {history.events.map((event, index) => (
                <li
                  key={`${event.occurred_at}-${index}`}
                  className="event-item"
                  data-event-action={event.action}
                  data-event-tone={eventTone(event.action)}
                >
                  <div className="event-body">
                    <div className="event-header">
                      <strong>{actions[event.action] ?? event.action}</strong>
                      {event.revision != null && (
                        <span className="event-revision">Revision {event.revision}</span>
                      )}
                    </div>
                    <time dateTime={event.occurred_at}>
                      {new Date(event.occurred_at).toLocaleString('vi-VN')}
                    </time>
                  </div>
                </li>
              ))}
            </ol>
          ) : (
            <p className="subtle history-empty">Chưa có sự kiện nào được ghi nhận.</p>
          )}
          <p className="subtle">
            Các sự kiện được đọc từ bản lưu máy chủ. Lần xử lý cũ chỉ dùng để đối chiếu.
          </p>
        </>
      )}
    </details>
  );
}
