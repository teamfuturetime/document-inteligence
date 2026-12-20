import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import type { Capabilities } from '../lib/api';
import { Introduction } from './Introduction';

function makeCapabilities(overrides: Partial<Capabilities> = {}): Capabilities {
  return {
    provider_mode: 'tesseract',
    ocr_ready: true,
    supported_schemas: ['hoa_don@1.0.0', 'don_de_nghi@1.0.0'],
    model_benchmark_status: 'not_measured',
    max_upload_bytes: 10 * 1024 * 1024,
    upload_media_types: ['image/png', 'image/jpeg', 'application/pdf'],
    features: { export: 'implemented' },
    ...overrides,
  };
}

describe('Introduction', () => {
  it('renders ready OCR status with success tone when connection and OCR are ready', () => {
    const { container } = render(
      <Introduction
        capabilities={makeCapabilities({ gemini_model: 'gemini-private' })}
        connectionStatus="ready"
        onStart={vi.fn()}
        onDemo={vi.fn()}
      />,
    );

    const statusPill = container.querySelector('.intro-status .status-pill');
    expect(statusPill).toHaveTextContent('OCR sẵn sàng');
    expect(statusPill).toHaveClass('tone-success');
    expect(container.querySelector('.intro-readiness-strip')).toHaveAttribute(
      'data-tone',
      'success',
    );
    expect(container).not.toHaveTextContent(/tesseract|gemini-private/i);
  });

  it('renders warning tone when OCR is not ready in fixture or unconfigured mode', () => {
    const { container } = render(
      <Introduction
        capabilities={makeCapabilities({ provider_mode: 'fixture', ocr_ready: false })}
        connectionStatus="ready"
        onStart={vi.fn()}
        onDemo={vi.fn()}
      />,
    );

    const statusPill = container.querySelector('.intro-status .status-pill');
    expect(statusPill).toHaveTextContent('OCR chưa sẵn sàng');
    expect(statusPill).toHaveClass('tone-warning');
    expect(container.querySelector('.intro-readiness-strip')).toHaveAttribute(
      'data-tone',
      'warning',
    );
    expect(container).not.toHaveTextContent(/fixture/i);
  });

  it('shows reconnecting warning without stale green even if cached ocr_ready is true', () => {
    const { container } = render(
      <Introduction
        capabilities={makeCapabilities({ provider_mode: 'tesseract', ocr_ready: true })}
        connectionStatus="reconnecting"
        onStart={vi.fn()}
        onDemo={vi.fn()}
      />,
    );

    const statusPill = container.querySelector('.intro-status .status-pill');
    expect(statusPill).toHaveTextContent('Đang kết nối lại OCR');
    expect(statusPill).toHaveClass('tone-warning');
    expect(statusPill).not.toHaveClass('tone-success');
    expect(container.querySelector('.intro-readiness-strip')).toHaveAttribute(
      'data-tone',
      'warning',
    );
    expect(container).not.toHaveTextContent(/tesseract|gemini-private/i);
  });

  it('shows backend waiting message when capabilities are not loaded yet', () => {
    const { container } = render(
      <Introduction
        capabilities={null}
        connectionStatus="not_ready"
        onStart={vi.fn()}
        onDemo={vi.fn()}
      />,
    );

    const statusPill = container.querySelector('.intro-status .status-pill');
    expect(statusPill).toHaveTextContent('OCR chưa sẵn sàng');
    expect(statusPill).toHaveClass('tone-warning');
    expect(screen.getByText(/Đang kiểm tra kết nối/)).toBeVisible();
  });

  it('renders hero preview, four workflow steps, disclaimers, and invokes CTA handlers', () => {
    const onStart = vi.fn();
    const onDemo = vi.fn();
    render(
      <Introduction
        capabilities={makeCapabilities({ provider_mode: 'fixture', ocr_ready: false })}
        connectionStatus="ready"
        onStart={onStart}
        onDemo={onDemo}
      />,
    );

    expect(screen.getByRole('heading', { name: 'OCR cho tài liệu tiếng Việt.' })).toBeVisible();
    expect(screen.getByRole('heading', { name: 'Trạng thái hiện tại' })).toBeVisible();
    expect(screen.getByRole('heading', { name: 'Từ ảnh nguồn đến bản đã kiểm tra' })).toBeVisible();
    const invoice = screen.getByRole('img', {
      name: 'Hóa đơn giả lập Mây Mart gồm 8 mặt hàng, tổng 500.000 đồng',
    });
    expect(invoice).toBeVisible();
    expect(invoice).toHaveAttribute('src', '/samples/invoice-may-mart.webp');
    expect(screen.getByText('01')).toBeVisible();
    expect(screen.getByText('04')).toBeVisible();
    expect(
      screen.getByText(
        /Confidence là heuristic chưa hiệu chỉnh; validation hợp lệ chưa chứng minh/,
      ),
    ).toBeVisible();

    fireEvent.click(screen.getByRole('button', { name: 'Bắt đầu xử lý tài liệu' }));
    expect(onStart).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: 'Xem mẫu minh họa' }));
    expect(onDemo).toHaveBeenCalledTimes(1);
  });
});
