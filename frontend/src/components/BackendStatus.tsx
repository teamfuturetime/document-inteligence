import { useId } from 'react';
import type { useLiveReadiness } from '../lib/readiness';

const descriptions = {
  ready: 'Sẵn sàng — backend đã kết nối.',
  not_ready: 'Chưa sẵn sàng — backend đang trả lời nhưng chưa thể nhận dạng.',
  reconnecting: 'Đang kết nối lại backend. Bản nháp được giữ; không tự gửi lại thao tác.',
};

export function BackendStatus({ connection }: { connection: ReturnType<typeof useLiveReadiness> }) {
  const id = useId();
  const ready = connection.status === 'ready';
  return (
    <div className="connection-indicator" data-status={connection.status}>
      <span
        role="status"
        aria-label="Trạng thái backend"
        aria-live="polite"
        aria-atomic="true"
        className="visually-hidden"
        id={id}
      >
        {descriptions[connection.status]}
      </span>
      {ready ? (
        <span
          className="connection-target"
          tabIndex={0}
          role="img"
          aria-label={descriptions.ready}
        />
      ) : (
        <button
          className="connection-target text-button"
          type="button"
          aria-label="Thử lại"
          aria-describedby={id}
          onClick={connection.retry}
        />
      )}
      <span className="connection-tip" aria-hidden="true">
        {ready
          ? 'Đã kết nối'
          : connection.status === 'not_ready'
            ? 'Chưa sẵn sàng. Bấm để thử lại.'
            : 'Đang kết nối lại. Bấm để thử lại.'}
      </span>
    </div>
  );
}
