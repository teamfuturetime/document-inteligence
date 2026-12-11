import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { PredictionValue } from './PredictionValue';
import { SelectedFile } from './SelectedFile';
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
});
