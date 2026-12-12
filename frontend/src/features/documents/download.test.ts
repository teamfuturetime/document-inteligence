import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { refreshSession } from '../../lib/session';
import { APIError } from './apiError';
import { downloadFile } from './download';
import { exportFilename } from './exportFormats';
import type { ExportFormat } from './exportFormats';

const filename = 'document-000131-r2.json';

beforeEach(async () => {
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => Response.json({ mode: 'local', user: null, csrf_token: null })),
  );
  await refreshSession();
  vi.stubGlobal('URL', {
    createObjectURL: vi.fn(() => 'blob:export-131'),
    revokeObjectURL: vi.fn(),
  });
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe('Binary download transport', () => {
  it.each([
    null,
    'attachment; filename="document-000131-r2.json"',
    'attachment; filename="../../private.docx"',
    "attachment; filename*=UTF-8''%2Ftmp%2Fevil.exe",
    'attachment; filename="document-other-r99.json"',
    'inline; filename="report.html"; filename="duplicate.json"',
  ])('keeps the requested canonical filename despite the header (%s)', async (header) => {
    vi.useFakeTimers();
    vi.stubGlobal(
      'fetch',
      vi.fn(
        async () =>
          new Response('{}', {
            headers: header ? { 'Content-Disposition': header } : {},
          }),
      ),
    );
    let downloaded = '';
    vi.mocked(HTMLAnchorElement.prototype.click).mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      downloaded = this.download;
    });
    await downloadFile('/export', exportFilename('000131', 2, 'json'));
    expect(downloaded).toBe(filename);
    await vi.runAllTimersAsync();
  });

  it.each(['../escape.json', 'a\\b.json', 'file\r\n.json', '\u202Eevil.json'])(
    'rejects unsafe names before fetching (%s)',
    async (name) => {
      const fetch = vi.fn();
      vi.stubGlobal('fetch', fetch);
      await expect(downloadFile('/export', name)).rejects.toThrow('Tên tệp');
      expect(fetch).not.toHaveBeenCalled();
    },
  );

  it.each(['xlsx', 'docx', 'png', 'pptx', 'JSON', '__proto__'])(
    'rejects an unimplemented format even if called outside the control (%s)',
    (format) => {
      expect(() => exportFilename('000131', 2, format as ExportFormat)).toThrow('chưa được hỗ trợ');
    },
  );

  it('downloads exact binary bytes with credentials and cleans the anchor and URL', async () => {
    vi.useFakeTimers();
    const bytes = new Uint8Array([0, 255, 1, 131]);
    const fetch = vi.fn(
      async () => new Response(bytes, { headers: { 'Content-Type': 'application/octet-stream' } }),
    );
    vi.stubGlobal('fetch', fetch);
    const controller = new AbortController();
    let clickedName = '';
    let clickedURL = '';
    vi.mocked(HTMLAnchorElement.prototype.click).mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      clickedName = this.download;
      clickedURL = this.href;
      expect(this.isConnected).toBe(true);
    });
    await downloadFile(
      '/documents/000131/export?run_id=run&revision=2',
      filename,
      controller.signal,
    );
    expect(fetch).toHaveBeenCalledOnce();
    expect(fetch.mock.calls[0]).toEqual([
      '/api/v1/documents/000131/export?run_id=run&revision=2',
      expect.objectContaining({ signal: expect.any(AbortSignal), credentials: 'same-origin' }),
    ]);
    const blob = vi.mocked(URL.createObjectURL).mock.calls[0][0] as Blob;
    expect(new Uint8Array(await blob.arrayBuffer())).toEqual(bytes);
    expect(clickedName).toBe(filename);
    expect(clickedURL).toBe('blob:export-131');
    expect(document.querySelector('a[download]')).toBeNull();
    expect(URL.revokeObjectURL).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(1000);
    expect(URL.revokeObjectURL).toHaveBeenCalledExactlyOnceWith('blob:export-131');
  });

  it('cleans up even if the browser refuses to click the attachment', async () => {
    vi.useFakeTimers();
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response('{}')),
    );
    vi.mocked(HTMLAnchorElement.prototype.click).mockImplementation(() => {
      throw new Error('click failed');
    });
    await expect(downloadFile('/export', filename)).rejects.toThrow('click failed');
    expect(document.querySelector('a[download]')).toBeNull();
    await vi.runAllTimersAsync();
    expect(URL.revokeObjectURL).toHaveBeenCalledExactlyOnceWith('blob:export-131');
  });

  it('never makes a blob URL from an API error, and allows a separate manual attempt', async () => {
    vi.useFakeTimers();
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(
        Response.json(
          { error: { code: 'REVISION_CONFLICT', message: 'Tải bản mới.', request_id: 'req-131' } },
          { status: 409 },
        ),
      )
      .mockResolvedValueOnce(new Response('{}'));
    vi.stubGlobal('fetch', fetch);
    const failure = downloadFile('/export', filename);
    await expect(failure).rejects.toBeInstanceOf(APIError);
    await expect(failure).rejects.toMatchObject({
      status: 409,
      code: 'REVISION_CONFLICT',
      requestId: 'req-131',
    });
    expect(URL.createObjectURL).not.toHaveBeenCalled();
    expect(HTMLAnchorElement.prototype.click).not.toHaveBeenCalled();
    expect(fetch).toHaveBeenCalledTimes(1);
    await downloadFile('/export', filename);
    expect(fetch).toHaveBeenCalledTimes(2);
    expect(HTMLAnchorElement.prototype.click).toHaveBeenCalledOnce();
    await vi.runAllTimersAsync();
  });
});
