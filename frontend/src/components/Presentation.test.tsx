import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { Button } from './Button';
import { Icon, type IconName } from './Icon';
import { Notice } from './Notice';
import { PredictionValue } from './PredictionValue';
import { SelectedFile } from './SelectedFile';
import { StatusPill } from './StatusPill';

describe('presentation keeps data semantics', () => {
  it('renders machine zero rather than a missing-value fallback', () => {
    render(<PredictionValue value={0} />);
    expect(screen.getByText('Máy: 0')).toBeVisible();
  });

  it('labels a missing prediction without inventing a value', () => {
    render(<PredictionValue value={null} />);
    expect(screen.getByText('Máy: Không trích xuất được')).toBeVisible();
  });

  it('exposes actual file identity and supports explicit clearing', () => {
    const clear = vi.fn();
    const file = new File(['sample'], 'hóa-đơn.png', { type: 'image/png' });
    render(<SelectedFile file={file} disabled={false} onClear={clear} />);
    expect(screen.getByText('hóa-đơn.png')).toBeVisible();
    fireEvent.click(screen.getByRole('button', { name: 'Bỏ tệp đã chọn' }));
    expect(clear).toHaveBeenCalledOnce();
  });

  it('cannot clear while an operation is busy', () => {
    const clear = vi.fn();
    render(<SelectedFile file={new File(['x'], 'sample.png')} disabled onClear={clear} />);
    fireEvent.click(screen.getByRole('button', { name: 'Bỏ tệp đã chọn' }));
    expect(clear).not.toHaveBeenCalled();
  });

  it('renders Button variants, StatusPill dot, Notice tones, and expanded SVG icons', () => {
    const retry = vi.fn();
    const icons: IconName[] = [
      'sun',
      'moon',
      'monitor',
      'search',
      'zoomIn',
      'zoomOut',
      'fit',
      'keyboard',
      'sparkles',
      'filter',
      'fileImage',
      'filePdf',
      'refresh',
      'layers',
      'chevronDown',
      'chevronRight',
    ];

    const { container } = render(
      <div>
        <Button variant="primary">Chính</Button>
        <Button variant="quiet">Nhẹ</Button>
        <Button variant="danger">Xóa</Button>
        <StatusPill tone="success" dot>
          Hoàn tất
        </StatusPill>
        <Notice message="Cần kiểm tra" retry={retry} />
        <Notice tone="info" message="Thông tin" />
        {icons.map((name) => (
          <Icon key={name} name={name} />
        ))}
      </div>,
    );

    expect(screen.getByRole('button', { name: 'Chính' })).toHaveClass('ui-button', 'primary');
    expect(screen.getByRole('button', { name: 'Nhẹ' })).toHaveClass('ui-button', 'text-button');
    expect(screen.getByRole('button', { name: 'Xóa' })).toHaveClass('ui-button', 'danger');
    expect(container.querySelector('.status-pill.tone-success .status-dot')).not.toBeNull();
    expect(screen.getByRole('alert')).toHaveTextContent('Cần kiểm tra');
    expect(screen.getByRole('status')).toHaveTextContent('Thông tin');

    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }));
    expect(retry).toHaveBeenCalledOnce();

    const svgs = container.querySelectorAll('svg.ui-icon');
    expect(svgs.length).toBeGreaterThanOrEqual(icons.length);
    for (const svg of svgs) {
      expect(svg).toHaveAttribute('aria-hidden', 'true');
    }
  });
});
