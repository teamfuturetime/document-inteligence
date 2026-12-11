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
                  <tr key={run.run_id}>
                    <td>
                      <code>{run.run_id.slice(0, 10)}</code>
                      {run.run_id === document.latest_run_id ? ' · mới nhất' : ''}
                    </td>
                    <td>
                      <StatusPill tone={statusTone(run.status)}>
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
          <ol className="event-list">
            {history.events.map((event, index) => (
              <li key={`${event.occurred_at}-${index}`}>
                <strong>{actions[event.action] ?? event.action}</strong>
                <time dateTime={event.occurred_at}>
                  {new Date(event.occurred_at).toLocaleString('vi-VN')}
                  {event.revision != null ? ` · revision ${event.revision}` : ''}
                </time>
              </li>
            ))}
          </ol>
          <p className="subtle">
            Các sự kiện được đọc từ bản lưu máy chủ. Lần xử lý cũ chỉ dùng để đối chiếu.
          </p>
        </>
      )}
    </details>
  );
}
