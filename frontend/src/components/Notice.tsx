import { Icon } from './Icon';
import { Button } from './Button';

export type NoticeTone = 'warning' | 'danger' | 'info' | 'success';

export function Notice({
  message,
  retry,
  tone = 'warning',
}: {
  message: string;
  retry?: () => void;
  tone?: NoticeTone;
}) {
  const iconName = tone === 'success' ? 'check' : 'alert';
  const role = tone === 'info' || tone === 'success' ? 'status' : 'alert';
  const classes = tone === 'warning' ? 'notice' : `notice tone-${tone}`;

  return (
    <div className={classes} role={role}>
      <Icon name={iconName} />
      <p>{message}</p>
      {retry && <Button onClick={retry}>Thử lại</Button>}
    </div>
  );
}
