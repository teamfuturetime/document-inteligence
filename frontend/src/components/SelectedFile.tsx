import { useEffect, useState } from 'react';
import { Button } from './Button';
import { Icon } from './Icon';
import { StatusPill, type StatusTone } from './StatusPill';

function isImageFile(file: File): boolean {
  return (
    file.type === 'image/png' ||
    file.type === 'image/jpeg' ||
    (!file.type && /\.(png|jpe?g)$/i.test(file.name))
  );
}

function isPdfFile(file: File): boolean {
  return file.type === 'application/pdf' || (!file.type && /\.pdf$/i.test(file.name));
}

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes.toLocaleString('vi-VN')} B`;
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toLocaleString('vi-VN', { maximumFractionDigits: 1 })} KiB`;
  }
  return `${(bytes / (1024 * 1024)).toLocaleString('vi-VN', { maximumFractionDigits: 2 })} MiB`;
}

function formatBadgeInfo(file: File): { label: string; tone: StatusTone } {
  if (file.type === 'image/png' || (!file.type && /\.png$/i.test(file.name))) {
    return { label: 'PNG', tone: 'info' };
  }
  if (file.type === 'image/jpeg' || (!file.type && /\.jpe?g$/i.test(file.name))) {
    return { label: 'JPEG', tone: 'info' };
  }
  if (isPdfFile(file)) {
    return { label: 'PDF', tone: 'warning' };
  }
  return { label: file.type || 'Chưa rõ', tone: 'neutral' };
}

export function SelectedFile({
  file,
  maxBytes = 5_242_880,
  disabled,
  onClear,
}: {
  file: File;
  maxBytes?: number;
  disabled: boolean;
  onClear: () => void;
}) {
  const imageFile = isImageFile(file);
  const pdfFile = isPdfFile(file);
  const badge = formatBadgeInfo(file);
  const [preview, setPreview] = useState<{ file: File; url: string } | null>(null);
  const [failedFile, setFailedFile] = useState<File | null>(null);

  useEffect(() => {
    setPreview(null);
    setFailedFile(null);
    if (pdfFile && file.size <= maxBytes) {
      const controller = new AbortController();
      const { signal } = controller;
      void import('./pdfThumbnail')
        .then(({ pdfThumbnail }) => pdfThumbnail(file, signal))
        .then((url) => {
          if (!signal.aborted) setPreview({ file, url });
        })
        .catch(() => {
          if (!signal.aborted) setFailedFile(file);
        });
      return () => controller.abort();
    }
    if (!imageFile || typeof URL.createObjectURL !== 'function') return;
    const url = URL.createObjectURL(file);
    setPreview({ file, url });
    return () => {
      if (typeof URL.revokeObjectURL === 'function') {
        URL.revokeObjectURL(url);
      }
    };
  }, [file, imageFile, pdfFile, maxBytes]);

  const previewUrl = preview?.file === file && failedFile !== file ? preview.url : null;

  return (
    <div className="selected-file" role="group" aria-label="Tệp đã chọn">
      {previewUrl ? (
        <span className={pdfFile ? 'selected-file-thumb-wrap is-pdf' : 'selected-file-thumb-wrap'}>
          <img
            className="selected-file-thumb"
            src={previewUrl}
            alt={`Xem trước ${file.name}`}
            onError={() => setFailedFile(file)}
          />
        </span>
      ) : (
        <span
          className={pdfFile ? 'selected-file-icon is-pdf' : 'selected-file-icon'}
          aria-hidden="true"
        >
          <Icon name={pdfFile ? 'filePdf' : imageFile ? 'fileImage' : 'document'} size={22} />
        </span>
      )}
      <div className="selected-file-info">
        <strong>{file.name}</strong>
        {pdfFile && failedFile === file && <small>Không thể xem trước PDF.</small>}
        <div className="selected-file-meta">
          <StatusPill tone={badge.tone} className="selected-file-badge">
            {badge.label}
          </StatusPill>
          <span className="selected-file-size">{formatFileSize(file.size)}</span>
          <span className="selected-file-mime">{file.type || 'Chưa xác định định dạng'}</span>
        </div>
      </div>
      <Button disabled={disabled} onClick={onClear} aria-label="Bỏ tệp đã chọn">
        <Icon name="close" />
      </Button>
    </div>
  );
}
