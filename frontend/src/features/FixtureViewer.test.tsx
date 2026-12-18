import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import baseFixture from '../../../contracts/examples/fixture-view.json';
import type { FixtureView } from '../lib/api';
import { FixtureViewer } from './FixtureViewer';

function cloneFixture(): FixtureView {
  return structuredClone(baseFixture) as FixtureView;
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('FixtureViewer', () => {
  it.each(['unconfigured', 'tesseract'] as const)(
    'shows non-fixture notice and skips fixture requests in %s mode',
    (mode) => {
      const fetchMock = vi.fn();
      vi.stubGlobal('fetch', fetchMock);
      render(<FixtureViewer mode={mode} />);

      expect(screen.getByRole('alert')).toHaveTextContent(/Chế độ fixture chưa bật/);
      expect(screen.queryByRole('combobox', { name: 'Chọn mẫu' })).not.toBeInTheDocument();
      expect(fetchMock).not.toHaveBeenCalled();
    },
  );

  it('renders read-only framing and updates active spotlight and SVG polygon on field selection', async () => {
    const fixture = cloneFixture();
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: string) => {
        if (input.endsWith('/fixtures')) {
          return {
            ok: true,
            json: async () => ({ prediction_source: 'fixture', sample_ids: ['fixture_001'] }),
          };
        }
        return { ok: true, json: async () => fixture };
      }),
    );

    const { container } = render(<FixtureViewer mode="fixture" />);

    expect(await screen.findByDisplayValue('Nguyễn Minh An')).toHaveAttribute('readonly');
    expect(screen.getByText('SYNTHETIC · CHỈ ĐỌC')).toBeVisible();
    expect(screen.getByText('CHỈ XEM')).toBeVisible();
    expect(screen.getByText(/Đang soi: Họ và tên/)).toBeVisible();
    expect(screen.getByText(/Văn bản vùng: “Nguyễn Minh An”/)).toBeVisible();
    expect(screen.getByRole('button', { name: 'Lưu nháp' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Xác nhận' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Xuất JSON' })).toBeDisabled();

    const evidenceSvg = screen.getByRole('img', { name: 'Vùng bằng chứng của trường đang chọn' });
    expect(evidenceSvg.querySelector('polygon')?.getAttribute('points')).toBe(
      '85,367 309,367 309,399 85,399',
    );
    expect(screen.getByRole('button', { name: 'Xem bằng chứng: Họ và tên' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );

    fireEvent.click(screen.getByRole('button', { name: 'Xem bằng chứng: Mã sinh viên' }));
    expect(screen.getByText(/Đang soi: Mã sinh viên/)).toBeVisible();
    expect(screen.getByText(/Văn bản vùng: “00390274”/)).toBeVisible();
    expect(evidenceSvg.querySelector('polygon')?.getAttribute('points')).toBe(
      '85,496 221,496 221,518 85,518',
    );
    expect(screen.getByRole('button', { name: 'Xem bằng chứng: Mã sinh viên' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    expect(container.querySelectorAll('.field-row.active')).toHaveLength(1);

    fireEvent.focus(screen.getByLabelText('Nội dung đề nghị'));
    expect(screen.getByText(/Đang soi: Nội dung đề nghị/)).toBeVisible();
    expect(evidenceSvg.querySelector('polygon')?.getAttribute('points')).toBe(
      '84,991 521,991 521,1024 84,1024',
    );
  });

  it('handles missing evidence, unreadable/missing observations, and validation issues', async () => {
    const fixture = cloneFixture();
    fixture.run.fields[1] = {
      ...fixture.run.fields[1],
      normalized_value: null,
      observation: 'unreadable',
      evidence_status: 'unavailable',
      evidence_span_ids: [],
    };
    fixture.run.fields[2] = {
      ...fixture.run.fields[2],
      normalized_value: null,
      observation: 'not_found',
      evidence_status: 'unavailable',
      evidence_span_ids: [],
    };
    fixture.validation_issues = [
      {
        code: 'MISSING_DATE',
        severity: 'error',
        field_path: 'date_of_birth',
        message: 'Ngày sinh không hợp lệ trong mẫu giả lập.',
      },
    ];

    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: string) => {
        if (input.endsWith('/fixtures')) {
          return {
            ok: true,
            json: async () => ({ prediction_source: 'fixture', sample_ids: ['fixture_001'] }),
          };
        }
        return { ok: true, json: async () => fixture };
      }),
    );

    render(<FixtureViewer mode="fixture" />);

    expect(await screen.findByText(/Không đọc được · Không có bằng chứng/)).toBeVisible();
    expect(screen.getByText(/Chưa tìm thấy · Không có bằng chứng/)).toBeVisible();
    expect(screen.getByText('Ngày sinh không hợp lệ trong mẫu giả lập.')).toBeVisible();

    fireEvent.click(screen.getByRole('button', { name: 'Xem bằng chứng: Mã sinh viên' }));
    expect(screen.getByText(/Không có vùng bằng chứng/)).toBeVisible();
    expect(
      screen
        .getByRole('img', { name: 'Vùng bằng chứng của trường đang chọn' })
        .querySelectorAll('polygon'),
    ).toHaveLength(0);
  });

  it('switches samples from the picker and retries failed fixture loads', async () => {
    const first = cloneFixture();
    const second = cloneFixture();
    second.sample_id = 'fixture_002';
    second.image_url = '/api/v1/fixtures/fixture_002/image';
    second.run.fields[0] = {
      ...second.run.fields[0],
      raw_value: 'Trần Thu Hà',
      normalized_value: 'Trần Thu Hà',
    };

    let shouldFailSecond = true;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (input: string) => {
        if (input.endsWith('/fixtures')) {
          return {
            ok: true,
            json: async () => ({
              prediction_source: 'fixture',
              sample_ids: ['fixture_001', 'fixture_002'],
            }),
          };
        }
        if (input.endsWith('/fixtures/fixture_002')) {
          if (shouldFailSecond) {
            return {
              ok: false,
              status: 500,
              json: async () => ({ error: { message: 'Lỗi tải mẫu fixture_002' } }),
            };
          }
          return { ok: true, json: async () => second };
        }
        return { ok: true, json: async () => first };
      }),
    );

    render(<FixtureViewer mode="fixture" />);
    expect(await screen.findByDisplayValue('Nguyễn Minh An')).toBeVisible();

    fireEvent.change(screen.getByLabelText('Chọn mẫu'), { target: { value: 'fixture_002' } });
    expect(await screen.findByRole('alert')).toHaveTextContent('Lỗi tải mẫu fixture_002');

    shouldFailSecond = false;
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }));
    await waitFor(() => expect(screen.getByDisplayValue('Trần Thu Hà')).toBeVisible());
  });
});
