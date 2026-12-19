import { Button } from './Button';
import { Icon } from './Icon';
import type { useLiveReadiness } from '../lib/readiness';

export function BackendStatus({ connection }: { connection: ReturnType<typeof useLiveReadiness> }) {
  return (
    <section
      className={`connection-banner connection-${connection.status}`}
      aria-label="Kết nối backend"
    >
      <Icon name={connection.status === 'ready' ? 'check' : 'alert'} size={16} />
      <p role="status" aria-label="Trạng thái backend" aria-live="polite" aria-atomic="true">
        {connection.status === 'ready'
          ? 'Sẵn sàng — backend đã kết nối.'
          : connection.status === 'not_ready'
            ? 'Chưa sẵn sàng — backend đang trả lời nhưng chưa thể nhận dạng.'
            : 'Đang kết nối lại backend. Bản nháp được giữ; không tự gửi lại thao tác.'}
      </p>
      {connection.status !== 'ready' && <Button onClick={connection.retry}>Thử lại</Button>}
    </section>
  );
}
