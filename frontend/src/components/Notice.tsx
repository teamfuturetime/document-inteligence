import { Icon } from './Icon';
import { Button } from './Button';

export function Notice({ message, retry }: { message: string; retry?: () => void }) {
  return (
    <div className="notice" role="alert">
      <Icon name="alert" />
      <p>{message}</p>
      {retry && <Button onClick={retry}>Thử lại</Button>}
    </div>
  );
}
