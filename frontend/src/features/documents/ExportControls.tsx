import { useId, useState } from 'react';
import type { Ref } from 'react';
import { exportFormats } from './exportFormats';
import type { ExportFormat } from './exportFormats';

export function ExportControls({
  buttonRef,
  disabled,
  downloading,
  failed,
  onExport,
  onFormatChange,
}: {
  buttonRef: Ref<HTMLButtonElement>;
  disabled: boolean;
  downloading: boolean;
  failed: boolean;
  onExport: (format: ExportFormat) => void;
  onFormatChange: () => void;
}) {
  const id = useId();
  const [format, setFormat] = useState<ExportFormat>('json');
  const label = exportFormats.find((item) => item.value === format)!.label;
  return (
    <div className="export-controls" role="group" aria-label="Xuất tệp" aria-busy={downloading}>
      <label htmlFor={id}>Định dạng xuất</label>
      <select
        id={id}
        value={format}
        disabled={disabled || downloading}
        onChange={(event) => {
          if (disabled || downloading) return;
          const selected = exportFormats.find((item) => item.value === event.target.value);
          if (selected && selected.value !== format) {
            setFormat(selected.value);
            onFormatChange();
          }
        }}
      >
        {exportFormats.map((item) => (
          <option key={item.value} value={item.value}>
            {item.label}
          </option>
        ))}
      </select>
      <button
        className="export-action"
        ref={buttonRef}
        disabled={disabled || downloading}
        onClick={() => onExport(format)}
      >
        {downloading
          ? 'Đang tải tệp…'
          : failed
            ? `Thử xuất lại ${label}`
            : `Xuất ${label} đã xác nhận`}
      </button>
      {format === 'docx' && (
        <p>
          Word là báo cáo chỉnh sửa được từ dữ liệu đã xác nhận, không phải bản khôi phục ảnh gốc.
        </p>
      )}
      {format === 'png' && (
        <p>PNG là phiếu kết quả từ dữ liệu đã xác nhận, không phải ảnh tài liệu gốc.</p>
      )}
      {format === 'pptx' && (
        <p>
          PowerPoint là báo cáo chỉnh sửa được từ dữ liệu đã xác nhận của tài liệu đang chọn, chưa
          phải dashboard tổng hợp nhiều tài liệu và không phục dựng bố cục ảnh nguồn.
        </p>
      )}
    </div>
  );
}
