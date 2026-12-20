import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { refreshSession } from '../../lib/session';
import { ReviewPanel } from './ReviewPanel';
import type { DocumentDetail } from './api';
import { exportFormats } from './exportFormats';

function detail(): DocumentDetail {
  return {
    document_id: '000131',
    document_type: 'hoa_don',
    filename: 'synthetic.png',
    data_origin: 'synthetic',
    input_sha256: 'a'.repeat(64),
    image_width: 100,
    image_height: 100,
    created_at: '2026-12-11T00:00:00Z',
    latest_run_id: 'run',
    status: 'succeeded',
    image_url: '/source',
    is_latest_run: true,
    definitions: [
      { field_id: 'seller_name', label: 'Đơn vị bán hàng', value_type: 'text', required: true },
    ],
    run: {
      run_id: 'run',
      status: 'succeeded',
      created_at: '2026-12-11T00:00:00Z',
      fields: [],
      spans: [],
    },
    review: {
      revision: 2,
      review_status: 'confirmed',
      saved_at: '2026-12-11T00:00:00Z',
      fields: { seller_name: { is_reviewed: true, reviewed_value: 'Đơn vị Mẫu' } },
      effective_data: { seller_name: 'Đơn vị Mẫu' },
      validation_issues: [],
    },
  };
}
function editor(document = detail(), backendReady = true) {
  return (
    <ReviewPanel
      document={document}
      backendReady={backendReady}
      onUpdated={vi.fn()}
      onDirtyChange={vi.fn()}
      onFieldChange={vi.fn()}
    />
  );
}
const exportButton = () => screen.getByRole('button', { name: 'Xuất JSON đã xác nhận' });
const labelFor = (format: string) => exportFormats.find((item) => item.value === format)!.label;

beforeEach(async () => {
  localStorage.clear();
  sessionStorage.clear();
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => Response.json({ mode: 'local', user: null, csrf_token: null })),
  );
  await refreshSession();
  vi.stubGlobal('URL', {
    createObjectURL: vi.fn(() => 'blob:control-131'),
    revokeObjectURL: vi.fn(),
  });
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
  vi.useFakeTimers();
});
afterEach(() => {
  vi.runOnlyPendingTimers();
  vi.useRealTimers();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  localStorage.clear();
  sessionStorage.clear();
});

describe('Export controls in persisted review', () => {
  it.each(['save', 'confirm'] as const)(
    'locks PowerPoint while %s is pending',
    async (operation) => {
      let finish!: (response: Response) => void;
      const fetch = vi.fn<(path: string) => Promise<Response>>(
        () => new Promise<Response>((resolve) => (finish = resolve)),
      );
      vi.stubGlobal('fetch', fetch);
      const document = detail();
      if (operation === 'confirm') document.review!.review_status = 'draft';
      const view = render(editor());
      const select = screen.getByRole('combobox', { name: 'Định dạng xuất' });
      fireEvent.change(select, { target: { value: 'pptx' } });
      view.rerender(editor(document));
      if (operation === 'save')
        fireEvent.change(screen.getByLabelText('Đơn vị bán hàng *'), {
          target: { value: 'Thay đổi cần lưu' },
        });
      await act(async () =>
        fireEvent.click(
          screen.getByRole('button', {
            name: operation === 'save' ? 'Lưu nháp' : 'Xác nhận bản lưu',
          }),
        ),
      );
      const button = screen.getByRole('button', { name: 'Xuất PowerPoint (PPTX) đã xác nhận' });
      expect(select).toBeDisabled();
      expect(button).toBeDisabled();
      fireEvent.click(button);
      expect(fetch).toHaveBeenCalledOnce();
      expect(fetch.mock.calls[0][0]).not.toContain('/export');
      await act(async () => finish(Response.json(document)));
      expect(URL.createObjectURL).not.toHaveBeenCalled();
    },
  );

  it('keeps PNG overflow guidance and request IDs until an explicit retry or format change', async () => {
    const failure = (id: string) =>
      Response.json(
        {
          error: {
            code: 'EXPORT_TOO_LARGE',
            message: 'Nội dung vượt giới hạn ô Excel.',
            request_id: id,
          },
        },
        { status: 422 },
      );
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(failure('png-A'))
      .mockResolvedValueOnce(failure('png-B'))
      .mockResolvedValueOnce(new Response('word bytes'));
    vi.stubGlobal('fetch', fetch);
    render(editor());
    const select = screen.getByRole('combobox', { name: 'Định dạng xuất' });
    fireEvent.change(select, { target: { value: 'png' } });
    expect(fetch).not.toHaveBeenCalled();
    await act(async () =>
      fireEvent.click(screen.getByRole('button', { name: 'Xuất PNG đã xác nhận' })),
    );
    const alert = screen.getByRole('alert', { name: 'Lỗi xuất tệp' });
    expect(alert).toHaveTextContent('Nội dung quá dài để xuất PNG.');
    expect(alert).toHaveTextContent('Chọn Word (DOCX) hoặc Excel (XLSX)');
    expect(alert).not.toHaveTextContent('giới hạn ô');
    expect(alert).toHaveTextContent('png-A');
    expect(alert).toHaveFocus();
    await act(async () => vi.advanceTimersByTimeAsync(1000));
    expect(select).toHaveValue('png');
    expect(fetch).toHaveBeenCalledOnce();
    expect(URL.createObjectURL).not.toHaveBeenCalled();
    await act(async () =>
      fireEvent.click(screen.getByRole('button', { name: 'Thử xuất lại PNG' })),
    );
    expect(alert).toHaveTextContent('png-B');
    expect(alert).not.toHaveTextContent('png-A');
    fireEvent.change(select, { target: { value: 'docx' } });
    expect(screen.queryByRole('alert', { name: 'Lỗi xuất tệp' })).not.toBeInTheDocument();
    expect(fetch).toHaveBeenCalledTimes(2);
    await act(async () =>
      fireEvent.click(screen.getByRole('button', { name: 'Xuất Word (DOCX) đã xác nhận' })),
    );
    expect(fetch.mock.calls.map(([path]) => path)).toEqual([
      '/api/v1/documents/000131/export/png?run_id=run&revision=2',
      '/api/v1/documents/000131/export/png?run_id=run&revision=2',
      '/api/v1/documents/000131/export/docx?run_id=run&revision=2',
    ]);
    expect(HTMLAnchorElement.prototype.click).toHaveBeenCalledOnce();
  });

  it.each(
    ['png', 'pptx'].flatMap((format) =>
      ['document', 'run', 'unmount'].map((context) => [format, context] as const),
    ),
  )('discards pending %s bytes when the editor context changes: %s', async (format, context) => {
    let finish!: (blob: Blob) => void;
    let signal!: AbortSignal;
    const fetch = vi.fn(async (_path, options: RequestInit) => {
      signal = options.signal!;
      return { ok: true, status: 200, blob: () => new Promise<Blob>((done) => (finish = done)) };
    });
    vi.stubGlobal('fetch', fetch);
    const view = render(editor());
    fireEvent.change(screen.getByRole('combobox', { name: 'Định dạng xuất' }), {
      target: { value: format },
    });
    await act(async () =>
      fireEvent.click(screen.getByRole('button', { name: `Xuất ${labelFor(format)} đã xác nhận` })),
    );
    // Workspace keys ReviewPanel by document/run identity; session teardown unmounts it.
    view.unmount();
    if (context !== 'unmount') {
      const next = detail();
      if (context === 'document') next.document_id = 'another';
      else next.run.run_id = 'another-run';
      render(editor(next));
    }
    expect(signal.aborted).toBe(true);
    await act(async () => {
      finish(new Blob(['late png']));
      await vi.advanceTimersByTimeAsync(1000);
    });
    expect(fetch).toHaveBeenCalledOnce();
    expect(URL.createObjectURL).not.toHaveBeenCalled();
    expect(screen.queryByRole('alert', { name: 'Lỗi xuất tệp' })).not.toBeInTheDocument();
  });
  it('keeps unexpected DOCX overflow guidance separate from Excel while retaining diagnostics', async () => {
    const fetch = vi.fn(async () =>
      Response.json(
        {
          error: {
            code: 'EXPORT_TOO_LARGE',
            message: 'Nội dung vượt giới hạn ô Excel.',
            request_id: 'docx-422',
          },
        },
        { status: 422 },
      ),
    );
    vi.stubGlobal('fetch', fetch);
    render(editor());
    fireEvent.change(screen.getByRole('combobox', { name: 'Định dạng xuất' }), {
      target: { value: 'docx' },
    });
    await act(async () =>
      fireEvent.click(screen.getByRole('button', { name: 'Xuất Word (DOCX) đã xác nhận' })),
    );
    const alert = screen.getByRole('alert', { name: 'Lỗi xuất tệp' });
    expect(alert).toHaveTextContent('Không xuất được báo cáo Word.');
    expect(alert).toHaveTextContent('EXPORT_TOO_LARGE');
    expect(alert).toHaveTextContent('docx-422');
    expect(alert).toHaveTextContent('chọn JSON');
    expect(alert).not.toHaveTextContent('Excel');
    expect(alert).toHaveFocus();
    expect(fetch).toHaveBeenCalledOnce();
    expect(URL.createObjectURL).not.toHaveBeenCalled();
  });
  it('explains Excel overflow, updates retry diagnostics, and requires a separate manual JSON action', async () => {
    const failure = (id: string) =>
      Response.json(
        { error: { code: 'EXPORT_TOO_LARGE', message: 'Vượt giới hạn ô.', request_id: id } },
        { status: 422 },
      );
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(failure('xlsx-A'))
      .mockResolvedValueOnce(failure('xlsx-B'))
      .mockResolvedValueOnce(new Response('{"complete":true}'));
    vi.stubGlobal('fetch', fetch);
    render(editor());
    const select = screen.getByRole('combobox', { name: 'Định dạng xuất' });
    fireEvent.change(select, { target: { value: 'xlsx' } });
    await act(async () =>
      fireEvent.click(screen.getByRole('button', { name: 'Xuất Excel (XLSX) đã xác nhận' })),
    );
    const alert = screen.getByRole('alert', { name: 'Lỗi xuất tệp' });
    expect(alert).toHaveTextContent('EXPORT_TOO_LARGE');
    expect(alert).toHaveTextContent('xlsx-A');
    expect(alert).toHaveTextContent('Chọn JSON trong Định dạng xuất');
    expect(alert).toHaveFocus();
    await act(async () => vi.advanceTimersByTimeAsync(1000));
    expect(fetch).toHaveBeenCalledTimes(1);
    expect(URL.createObjectURL).not.toHaveBeenCalled();
    await act(async () =>
      fireEvent.click(screen.getByRole('button', { name: 'Thử xuất lại Excel (XLSX)' })),
    );
    expect(alert).toHaveTextContent('xlsx-B');
    expect(alert).not.toHaveTextContent('xlsx-A');
    expect(fetch).toHaveBeenCalledTimes(2);
    fireEvent.change(select, { target: { value: 'json' } });
    expect(screen.queryByRole('alert', { name: 'Lỗi xuất tệp' })).not.toBeInTheDocument();
    expect(fetch).toHaveBeenCalledTimes(2);
    await act(async () => fireEvent.click(exportButton()));
    expect(fetch.mock.calls.map(([path]) => path)).toEqual([
      '/api/v1/documents/000131/export/xlsx?run_id=run&revision=2',
      '/api/v1/documents/000131/export/xlsx?run_id=run&revision=2',
      '/api/v1/documents/000131/export?run_id=run&revision=2',
    ]);
    expect(URL.createObjectURL).toHaveBeenCalledOnce();
    expect(HTMLAnchorElement.prototype.click).toHaveBeenCalledOnce();
  });

  it.each(['json', 'xlsx', 'docx', 'png', 'pptx'])(
    'blocks %s when persisted invoice v2 has validation errors',
    (format) => {
      const document = detail();
      const fetch = vi.fn();
      vi.stubGlobal('fetch', fetch);
      const view = render(editor(document));
      fireEvent.change(screen.getByRole('combobox', { name: 'Định dạng xuất' }), {
        target: { value: format },
      });
      view.rerender(
        editor({
          ...document,
          review: { ...document.review!, invoice_errors: ['Sai định dạng số lượng.'] },
        }),
      );
      const button = screen.getByRole('button', {
        name: `Xuất ${labelFor(format)} đã xác nhận`,
      });
      expect(button).toBeDisabled();
      fireEvent.click(button);
      expect(fetch).not.toHaveBeenCalled();
    },
  );
  it.each(['xlsx', 'docx', 'png', 'pptx'] as const)(
    'switches to %s without replaying or relabelling stale export diagnostics',
    async (format) => {
      const fetch = vi
        .fn()
        .mockResolvedValueOnce(
          Response.json(
            { error: { code: 'REVISION_CONFLICT', message: 'Old conflict', request_id: 'json-A' } },
            { status: 409 },
          ),
        )
        .mockResolvedValueOnce(
          Response.json(
            {
              error: {
                code: 'INTERNAL_ERROR',
                message: 'New format failure',
                request_id: `${format}-B`,
              },
            },
            { status: 500 },
          ),
        );
      vi.stubGlobal('fetch', fetch);
      render(editor());
      await act(async () => fireEvent.click(exportButton()));
      expect(screen.getByRole('alert', { name: 'Lỗi xuất tệp' })).toHaveTextContent('json-A');
      fireEvent.change(screen.getByRole('combobox', { name: 'Định dạng xuất' }), {
        target: { value: format },
      });
      expect(screen.queryByRole('alert', { name: 'Lỗi xuất tệp' })).not.toBeInTheDocument();
      expect(fetch).toHaveBeenCalledTimes(1);
      await act(async () =>
        fireEvent.click(
          screen.getByRole('button', {
            name: `Xuất ${labelFor(format)} đã xác nhận`,
          }),
        ),
      );
      const alert = screen.getByRole('alert', { name: 'Lỗi xuất tệp' });
      expect(alert).toHaveTextContent('INTERNAL_ERROR');
      expect(alert).toHaveTextContent(`${format}-B`);
      expect(alert).not.toHaveTextContent('json-A');
      expect(alert).toHaveFocus();
      expect(fetch.mock.calls[1][0]).toBe(
        `/api/v1/documents/000131/export/${format}?run_id=run&revision=2`,
      );
      expect(URL.createObjectURL).not.toHaveBeenCalled();
    },
  );
  it('labels a subsequent save failure as review feedback after an export failure', async () => {
    const fetch = vi.fn(async () =>
      Response.json(
        {
          error: {
            code: 'FAILED',
            message: 'Thao tác thất bại.',
          },
        },
        { status: 500 },
      ),
    );
    vi.stubGlobal('fetch', fetch);
    render(editor());
    await act(async () => {
      fireEvent.click(exportButton());
    });
    expect(screen.getByRole('alert', { name: 'Lỗi xuất tệp' })).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Đơn vị bán hàng *'), {
      target: { value: 'Chỉnh sửa mới' },
    });
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }));
    });
    expect(screen.getByRole('alert', { name: 'Lỗi lưu bản rà soát' })).toBeInTheDocument();
    expect(screen.queryByRole('alert', { name: 'Lỗi xuất tệp' })).not.toBeInTheDocument();
    expect(screen.getByRole('status', { name: 'Trạng thái lưu' })).toHaveTextContent(
      'Lưu thất bại.',
    );
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it.each(
    [false, true].flatMap((move) =>
      ['json', 'png', 'pptx'].map((format) => [move, format] as const),
    ),
  )('restores export focus without overriding a focus move (%s, %s)', async (move, format) => {
    let finish!: (blob: Blob) => void;
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => ({
        ok: true,
        status: 200,
        blob: () => new Promise<Blob>((done) => (finish = done)),
      })),
    );
    render(
      <>
        <button>Điểm đến khác</button>
        {editor()}
      </>,
    );
    fireEvent.change(screen.getByRole('combobox', { name: 'Định dạng xuất' }), {
      target: { value: format },
    });
    const button = screen.getByRole('button', { name: `Xuất ${labelFor(format)} đã xác nhận` });
    await act(async () => {
      button.focus();
      fireEvent.click(button);
    });
    expect(screen.getByRole('group', { name: 'Xuất tệp' })).toHaveAttribute('aria-busy', 'true');
    const other = screen.getByRole('button', { name: 'Điểm đến khác' });
    // Browsers drop focus when an active button becomes disabled; emulate that explicitly.
    act(() => {
      if (move) other.focus();
      else button.blur();
    });
    await act(async () => {
      finish(new Blob(['{}']));
    });
    expect(move ? other : button).toHaveFocus();
    expect(screen.getByRole('group', { name: 'Xuất tệp' })).toHaveAttribute('aria-busy', 'false');
  });

  it('defaults to JSON alongside Excel and keeps the JSON endpoint, run/revision, Blob and filename', async () => {
    const artifact = {
      document_id: '000131',
      run_id: 'run',
      revision: 2,
      data: { seller_name: 'Đơn vị Mẫu', total_amount: 0 },
    };
    const fetch = vi.fn(async () => Response.json(artifact));
    vi.stubGlobal('fetch', fetch);
    render(editor());
    expect(screen.getByRole('combobox', { name: 'Định dạng xuất' })).toHaveValue('json');
    expect(
      within(screen.getByRole('combobox', { name: 'Định dạng xuất' }))
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['JSON', 'Excel (XLSX)', 'Word (DOCX)', 'PNG', 'PowerPoint (PPTX)']);
    let name = '';
    vi.mocked(HTMLAnchorElement.prototype.click).mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      name = this.download;
    });
    await act(async () => {
      fireEvent.click(exportButton());
    });
    expect(fetch).toHaveBeenCalledExactlyOnceWith(
      '/api/v1/documents/000131/export?run_id=run&revision=2',
      expect.anything(),
    );
    expect(name).toBe('document-000131-r2.json');
    const blob = vi.mocked(URL.createObjectURL).mock.calls[0][0] as Blob;
    expect(JSON.parse(await blob.text())).toEqual(artifact);
    expect(screen.getByRole('status', { name: 'Trạng thái lưu' })).toHaveTextContent(
      'Đã gửi tệp xuất từ bản xác nhận đến trình duyệt.',
    );
  });

  it.each(
    ['json', 'docx', 'png', 'pptx'].flatMap((format) =>
      ['draft', 'dirty', 'old_run', 'no_review', 'processing', 'invalid', 'offline'].map(
        (state) => [format, state] as const,
      ),
    ),
  )('does not request a %s export in %s state', async (format, state) => {
    const document = detail();
    if (state === 'draft') document.review!.review_status = 'draft';
    if (state === 'old_run') document.is_latest_run = false;
    if (state === 'no_review') document.review = null;
    if (state === 'processing') document.run.status = 'running';
    if (state === 'invalid')
      document.review!.validation_issues = [
        {
          field_path: 'seller_name',
          code: 'REQUIRED',
          message: 'Thiếu dữ liệu.',
          severity: 'error',
        },
      ];
    const fetch = vi.fn();
    vi.stubGlobal('fetch', fetch);
    const view = render(editor());
    fireEvent.change(screen.getByRole('combobox', { name: 'Định dạng xuất' }), {
      target: { value: format },
    });
    view.rerender(editor(document, state !== 'offline'));
    if (state === 'dirty')
      fireEvent.change(screen.getByLabelText('Đơn vị bán hàng *'), {
        target: { value: 'Chưa lưu' },
      });
    const button = screen.getByRole('button', { name: `Xuất ${labelFor(format)} đã xác nhận` });
    expect(button).toBeDisabled();
    fireEvent.click(button);
    expect(fetch).not.toHaveBeenCalled();
  });

  it.each(
    [false, true].flatMap((dirty) =>
      (['json', 'xlsx', 'docx', 'png', 'pptx'] as const).map((format) => [dirty, format] as const),
    ),
  )(
    'keeps invoice rows and server bytes behind export guards (dirty row: %s, format: %s)',
    async (dirtyRow, format) => {
      const document = detail();
      const row_id = 'b'.repeat(32);
      document.run.invoice = {
        header: {},
        rows: [
          {
            row_id,
            cells: {
              product_code: { observation: 'found', raw_value: '001', normalized_value: '001' },
            },
          },
        ],
      };
      document.review!.invoice_edits = {
        header: {},
        rows: [{ row_id, cells: { product_code: { is_reviewed: true, reviewed_value: null } } }],
      };
      const bytes =
        format !== 'json'
          ? new Uint8Array([0x50, 0x4b, 0, 255, 17])
          : JSON.stringify({
              schema_version: '2.0.0',
              document_id: document.document_id,
              run_id: document.run.run_id,
              revision: document.review!.revision,
              data: { items: [{ product_code: null, quantity: '1.5', discount_amount: 0 }] },
            });
      let finish!: (response: Response) => void;
      const fetch = vi.fn(() => new Promise<Response>((resolve) => (finish = resolve)));
      vi.stubGlobal('fetch', fetch);
      render(editor(document));
      fireEvent.change(screen.getByRole('combobox', { name: 'Định dạng xuất' }), {
        target: { value: format },
      });
      const button = () =>
        screen.getByRole('button', {
          name: `Xuất ${labelFor(format)} đã xác nhận`,
        });
      const cell = screen.getByLabelText('Mã hàng dòng 1');
      expect(cell).toHaveValue('');
      expect(button()).toBeEnabled();
      if (dirtyRow) {
        fireEvent.change(cell, { target: { value: 'Chưa lưu' } });
        expect(button()).toBeDisabled();
        fireEvent.click(button());
        expect(fetch).not.toHaveBeenCalled();
        expect(URL.createObjectURL).not.toHaveBeenCalled();
        return;
      }
      await act(async () => {
        button().dispatchEvent(new MouseEvent('click', { bubbles: true }));
        button().dispatchEvent(new MouseEvent('click', { bubbles: true }));
      });
      expect(cell).toBeDisabled();
      expect(screen.getByRole('button', { name: 'Xóa dòng 1' })).toBeDisabled();
      expect(screen.getByRole('button', { name: '+ Thêm dòng' })).toBeDisabled();
      expect(screen.getByRole('button', { name: 'Khôi phục Mã hàng dòng 1' })).toBeDisabled();
      expect(fetch).toHaveBeenCalledExactlyOnceWith(
        `/api/v1/documents/000131/export${format === 'json' ? '' : `/${format}`}?run_id=run&revision=2`,
        expect.anything(),
      );
      await act(async () => finish(new Response(bytes)));
      const blob = vi.mocked(URL.createObjectURL).mock.calls[0][0] as Blob;
      if (typeof bytes === 'string') expect(await blob.text()).toBe(bytes);
      else expect(new Uint8Array(await blob.arrayBuffer())).toEqual(bytes);
      expect(cell).toBeEnabled();
      expect(cell).toHaveValue('');
      expect(button()).toBeEnabled();
    },
  );

  it('prevents same-turn double activation and disables controls during Blob delivery', async () => {
    let finish!: (blob: Blob) => void;
    const fetch = vi.fn(async () => ({
      ok: true,
      status: 200,
      blob: () => new Promise<Blob>((done) => (finish = done)),
    }));
    vi.stubGlobal('fetch', fetch);
    render(editor());
    const button = exportButton();
    await act(async () => {
      button.dispatchEvent(new MouseEvent('click', { bubbles: true }));
      button.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    });
    expect(fetch).toHaveBeenCalledOnce();
    expect(screen.getByRole('button', { name: 'Đang tải tệp…' })).toBeDisabled();
    expect(screen.getByRole('combobox', { name: 'Định dạng xuất' })).toBeDisabled();
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toBeDisabled();
    await act(async () => {
      finish(new Blob(['{}']));
    });
    expect(HTMLAnchorElement.prototype.click).toHaveBeenCalledOnce();
    expect(exportButton()).toBeEnabled();
  });

  it('announces API failures with request ID and retries only after explicit activation', async () => {
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(
        Response.json(
          {
            error: {
              code: 'EXPORT_FAILED',
              message: 'Không tạo được tệp.',
              request_id: 'req-export',
            },
          },
          { status: 500 },
        ),
      )
      .mockResolvedValueOnce(new Response('{}'));
    vi.stubGlobal('fetch', fetch);
    render(editor());
    await act(async () => {
      exportButton().focus();
      fireEvent.click(exportButton());
    });
    const error = screen.getByRole('alert', { name: 'Lỗi xuất tệp' });
    expect(error).toHaveTextContent('Không tạo được tệp.');
    expect(error).toHaveTextContent('req-export');
    expect(error).toHaveFocus();
    expect(screen.getByRole('status', { name: 'Trạng thái lưu' })).toHaveTextContent(
      'Xuất tệp thất bại.',
    );
    await act(async () => {
      await vi.advanceTimersByTimeAsync(1000);
    });
    expect(fetch).toHaveBeenCalledOnce();
    expect(URL.createObjectURL).not.toHaveBeenCalled();
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: 'Thử xuất lại JSON' }));
    });
    expect(fetch).toHaveBeenCalledTimes(2);
    expect(screen.queryByRole('alert', { name: 'Lỗi xuất tệp' })).not.toBeInTheDocument();
    expect(exportButton()).toBeEnabled();
  });

  it.each(['json', 'docx', 'png', 'pptx'])(
    'announces the latest %s export error and request ID when retrying after a conflict',
    async (format) => {
      const fetch = vi
        .fn()
        .mockResolvedValueOnce(
          Response.json(
            {
              error: {
                code: 'REVISION_CONFLICT',
                message: 'Revision conflict.',
                request_id: 'request-A',
              },
            },
            { status: 409 },
          ),
        )
        .mockResolvedValueOnce(
          Response.json(
            {
              error: {
                code: 'EXPORT_FAILED',
                message: 'Export failed.',
                request_id: 'request-B',
              },
            },
            { status: 500 },
          ),
        );
      vi.stubGlobal('fetch', fetch);
      render(editor());
      fireEvent.change(screen.getByRole('combobox', { name: 'Định dạng xuất' }), {
        target: { value: format },
      });
      await act(async () => {
        fireEvent.click(
          screen.getByRole('button', { name: `Xuất ${labelFor(format)} đã xác nhận` }),
        );
      });
      const firstError = screen.getByRole('alert', { name: 'Lỗi xuất tệp' });
      expect(firstError).toHaveTextContent('REVISION_CONFLICT');
      expect(firstError).toHaveTextContent('request-A');
      await act(async () => {
        await vi.advanceTimersByTimeAsync(1000);
      });
      expect(fetch).toHaveBeenCalledOnce();
      await act(async () => {
        const retry = screen.getByRole('button', { name: `Thử xuất lại ${labelFor(format)}` });
        retry.focus();
        fireEvent.click(retry);
      });
      expect(fetch).toHaveBeenCalledTimes(2);
      const latestError = screen.getByRole('alert', { name: 'Lỗi xuất tệp' });
      expect(latestError).toHaveTextContent('EXPORT_FAILED');
      expect(latestError).toHaveTextContent('Export failed.');
      expect(latestError).toHaveTextContent('request-B');
      expect(latestError).not.toHaveTextContent('REVISION_CONFLICT');
      expect(latestError).not.toHaveTextContent('request-A');
      expect(latestError).toHaveAttribute('aria-atomic', 'true');
      expect(latestError).toHaveFocus();
      expect(URL.createObjectURL).not.toHaveBeenCalled();
      expect(HTMLAnchorElement.prototype.click).not.toHaveBeenCalled();
    },
  );

  it('aborts a pending export on disconnect and never replays it after reconnect', async () => {
    let finish!: (blob: Blob) => void;
    let signal!: AbortSignal;
    const fetch = vi.fn(async (_path, options: RequestInit) => {
      signal = options.signal!;
      return { ok: true, status: 200, blob: () => new Promise<Blob>((done) => (finish = done)) };
    });
    vi.stubGlobal('fetch', fetch);
    const document = detail();
    const view = render(editor(document));
    await act(async () => {
      fireEvent.click(exportButton());
    });
    view.rerender(editor(document, false));
    expect(signal.aborted).toBe(true);
    view.rerender(editor(document, true));
    await act(async () => {
      finish(new Blob(['old bytes']));
      await vi.advanceTimersByTimeAsync(1000);
    });
    expect(URL.createObjectURL).not.toHaveBeenCalled();
    expect(fetch).toHaveBeenCalledOnce();
    expect(exportButton()).toBeEnabled();
  });
});
