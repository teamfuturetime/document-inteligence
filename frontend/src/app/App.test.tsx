import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import fixture from '../../../contracts/examples/fixture-view.json';
import readiness from '../../../contracts/examples/readiness-not-ready.json';
import { THEME_STORAGE_KEY, initTheme } from '../lib/theme';
import { App } from './App';

const capabilities = {
  provider_mode: 'fixture',
  ocr_ready: false,
  supported_schemas: ['don_de_nghi@1.0.0'],
  model_benchmark_status: 'not_measured',
  features: { export: 'planned' },
};
function mockAPI(options: { mode?: string; empty?: boolean } = {}) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (path: string) => {
      let value: unknown;
      if (path.endsWith('/readiness')) return { status: 503, json: async () => readiness };
      if (path.endsWith('/auth/session'))
        return {
          ok: true,
          status: 200,
          json: async () => ({ mode: 'local', user: null, csrf_token: null }),
        };
      if (path.endsWith('/capabilities'))
        value = { ...capabilities, provider_mode: options.mode ?? 'fixture' };
      else if (path.endsWith('/fixtures'))
        value = { prediction_source: 'fixture', sample_ids: options.empty ? [] : ['fixture_001'] };
      else value = fixture;
      return { ok: true, json: async () => value };
    }),
  );
}
beforeEach(() => {
  window.localStorage.clear();
  document.documentElement.removeAttribute('data-theme');
});
afterEach(() => vi.unstubAllGlobals());

describe('Giao diện foundation trung thực', () => {
  it('ghi rõ fixture và khóa chức năng chưa triển khai', async () => {
    mockAPI();
    render(<App />);
    fireEvent.click(screen.getByRole('button', { name: 'Mẫu minh họa' }));
    expect(await screen.findByDisplayValue('Nguyễn Minh An')).toHaveAttribute('readonly');
    expect(screen.getByText('Mẫu giả lập — chưa chạy OCR')).toBeVisible();
    expect(screen.getByRole('button', { name: 'Xuất JSON' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Xác nhận' })).toBeDisabled();
    expect(screen.getByText(/Một số dự đoán sai có chủ ý/)).toBeVisible();
    fireEvent.click(screen.getByRole('button', { name: 'Xem bằng chứng: Họ và tên' }));
    expect(
      screen
        .getByRole('img', { name: 'Vùng bằng chứng của trường đang chọn' })
        .querySelector('polygon'),
    ).not.toBeNull();
  });

  it('chế độ unconfigured không tự fallback sang fixture', async () => {
    mockAPI({ mode: 'unconfigured' });
    render(<App />);
    fireEvent.click(screen.getByRole('button', { name: 'Mẫu minh họa' }));
    expect(await screen.findByText(/Chế độ fixture chưa bật/)).toBeVisible();
    expect(within(screen.getByRole('main')).queryByRole('combobox')).not.toBeInTheDocument();
    expect(
      vi
        .mocked(fetch)
        .mock.calls.every(([path]) =>
          ['/capabilities', '/readiness', '/auth/session'].some((suffix) =>
            String(path).endsWith(suffix),
          ),
        ),
    ).toBe(true);
  });

  it('cho biết lỗi backend và tải lại sau khi sửa kết nối', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('Mất kết nối')));
    render(<App />);
    await waitFor(() => expect(fetch).toHaveBeenCalled());
    expect(screen.getByRole('status', { name: 'Trạng thái backend' })).toHaveTextContent(
      'Đang kết nối lại',
    );
    mockAPI();
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }));
    expect(
      await screen.findByText(/Chưa sẵn sàng — backend đang trả lời/, {}, { timeout: 2500 }),
    ).toBeVisible();
    expect(screen.getByRole('contentinfo')).not.toHaveTextContent(/provider|fixture/i);
  });

  it('hiển thị catalogue trống', async () => {
    mockAPI({ empty: true });
    render(<App />);
    fireEvent.click(screen.getByRole('button', { name: 'Mẫu minh họa' }));
    expect(await screen.findByText('Chưa có mẫu minh họa.')).toBeVisible();
    expect(screen.queryByRole('button', { name: 'Xuất JSON' })).not.toBeInTheDocument();
  });

  it('lưu lựa chọn giao diện qua các lần tải lại và chuyển focus về main khi đổi trang', async () => {
    mockAPI();
    const cleanup = initTheme();
    const firstRender = render(<App />);

    const header = screen.getByRole('banner');
    fireEvent.click(within(header).getByRole('button', { name: 'Chế độ tối' }));
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');

    fireEvent.click(screen.getByRole('button', { name: 'Mẫu minh họa' }));
    expect(
      await screen.findByRole('heading', { name: 'Đối chiếu theo từng trường' }),
    ).toBeVisible();
    expect(screen.getByRole('main')).toHaveFocus();

    firstRender.unmount();
    cleanup();

    const cleanupSecond = initTheme();
    render(<App />);
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(
      within(screen.getByRole('banner')).getByRole('button', { name: 'Chế độ tối' }),
    ).toHaveAttribute('aria-pressed', 'true');
    cleanupSecond();
  });
});
