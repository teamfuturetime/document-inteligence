import { Icon } from './Icon';
import { Button } from './Button';
export function SelectedFile({
  file,
  disabled,
  onClear,
}: {
  file: File;
  disabled: boolean;
  onClear: () => void;
}) {
  return (
    <div className="selected-file" role="group" aria-label="Tệp đã chọn">
      <span className="selected-file-icon">
        <Icon name="document" />
      </span>
      <div>
        <strong>{file.name}</strong>
        <span>
          {(file.size / 1024).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} KiB ·{' '}
          {file.type || 'Chưa xác định định dạng'}
        </span>
      </div>
      <Button disabled={disabled} onClick={onClear} aria-label="Bỏ tệp đã chọn">
        <Icon name="close" />
      </Button>
    </div>
  );
}
