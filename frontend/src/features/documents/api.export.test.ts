import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { getSessionSnapshot, login, logout, refreshSession } from '../../lib/session';
import { downloadExport } from './api';
import type { DocumentDetail } from './api';
import { exportFilename, exportFormats } from './exportFormats';
import type { ExportFormat } from './exportFormats';

// This API seam consumes only persisted identity/run/revision, never editable fields.
const document = {
  document_id: '000133',
  run: { run_id: 'run/+?&' },
  review: { revision: 2 },
} as DocumentDetail;

beforeEach(async () => {
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => Response.json({ mode: 'local', user: null, csrf_token: null })),
  );
  await refreshSession();
  vi.stubGlobal('URL', {
    createObjectURL: vi.fn(() => 'blob:export-133'),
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
});

it('registers JSON first, Excel, Word, PNG and PowerPoint with canonical extensions only', () => {
  expect(exportFormats.map((item) => item.value)).toEqual(['json', 'xlsx', 'docx', 'png', 'pptx']);
  expect(exportFilename('000133', 2, 'xlsx')).toBe('document-000133-r2.xlsx');
  expect(exportFilename('000135', 3, 'docx')).toBe('document-000135-r3.docx');
  expect(exportFilename('000137', 4, 'png')).toBe('document-000137-r4.png');
  expect(exportFilename('000139', 5, 'pptx')).toBe('document-000139-r5.pptx');
  expect(() => exportFilename('000139', 5, 'PPTX' as ExportFormat)).toThrow();
  expect(() => exportFilename('../private', 2, 'xlsx')).toThrow();
});

it.each(['json', 'xlsx', 'docx', 'png', 'pptx'] as const)(
  'downloads %s server bytes with persisted query and filename',
  async (format) => {
    const bytes = new Uint8Array([0x50, 0x4b, 0, 255, 17]);
    const fetch = vi.fn(
      async () =>
        new Response(bytes, {
          headers: { 'Content-Disposition': 'attachment; filename="evil.html"' },
        }),
    );
    vi.stubGlobal('fetch', fetch);
    let filename = '';
    vi.mocked(HTMLAnchorElement.prototype.click).mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      filename = this.download;
    });
    await downloadExport(document, undefined, format);
    const suffix = format === 'json' ? '' : `/${format}`;
    expect(fetch).toHaveBeenCalledExactlyOnceWith(
      `/api/v1/documents/000133/export${suffix}?run_id=run%2F%2B%3F%26&revision=2`,
      expect.objectContaining({ credentials: 'same-origin', signal: expect.any(AbortSignal) }),
    );
    expect(filename).toBe(`document-000133-r2.${format}`);
    const blob = vi.mocked(URL.createObjectURL).mock.calls[0][0] as Blob;
    expect(new Uint8Array(await blob.arrayBuffer())).toEqual(bytes);
    expect(window.document.querySelector('a[download]')).toBeNull();
    await vi.advanceTimersByTimeAsync(1000);
    expect(URL.revokeObjectURL).toHaveBeenCalledExactlyOnceWith('blob:export-133');
  },
);

it('uses the existing JSON endpoint when format is omitted', async () => {
  const fetch = vi.fn<(path: string) => Promise<Response>>().mockResolvedValue(new Response('{}'));
  vi.stubGlobal('fetch', fetch);
  await downloadExport(document);
  expect(fetch.mock.calls[0][0]).toContain('/export?');
});

it.each(
  (['xlsx', 'docx', 'png', 'pptx'] as const).flatMap((format) =>
    [401, 403, 404, 409, 422, 500].map((status) => [format, status] as const),
  ),
)('preserves %s HTTP %s diagnostics without a download or replay', async (format, status) => {
  const fetch = vi.fn(async () =>
    Response.json(
      {
        error: {
          code: 'EXPORT_REJECTED',
          message: 'Không tải được tệp.',
          request_id: `${format}-${status}`,
        },
      },
      { status },
    ),
  );
  vi.stubGlobal('fetch', fetch);
  await expect(downloadExport(document, undefined, format)).rejects.toMatchObject({
    status,
    code: 'EXPORT_REJECTED',
    requestId: `${format}-${status}`,
  });
  await vi.advanceTimersByTimeAsync(1000);
  expect(fetch).toHaveBeenCalledOnce();
  expect(URL.createObjectURL).not.toHaveBeenCalled();
  expect(HTMLAnchorElement.prototype.click).not.toHaveBeenCalled();
});

it.each(
  (['xlsx', 'docx', 'png', 'pptx'] as const).flatMap((format) =>
    ['abort', 'logout', 'switch', 'verify', 'reconnect'].map(
      (interruption) => [format, interruption] as const,
    ),
  ),
)(
  'cancels late %s bytes after %s and requires a new explicit download',
  async (format, interruption) => {
    const alpha = {
      mode: 'session',
      user: { id: 'a'.repeat(32), username: 'alpha' },
      csrf_token: 'a',
    };
    const beta = {
      mode: 'session',
      user: { id: 'b'.repeat(32), username: 'beta' },
      csrf_token: 'b',
    };
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => Response.json(alpha)),
    );
    await refreshSession();
    let finish!: (blob: Blob) => void;
    let entered!: () => void;
    const bodyStarted = new Promise<void>((resolve) => (entered = resolve));
    let transport!: AbortSignal;
    let exports = 0;
    const fetch = vi.fn(async (path: string, options?: RequestInit) => {
      if (path.endsWith('/auth/session')) return Response.json(alpha);
      if (path.endsWith('/auth/logout')) return new Response('{}');
      if (path.endsWith('/auth/login')) return Response.json(beta);
      exports++;
      expect(path).toContain(`/export/${format}?`);
      if (exports > 1) return new Response(new Uint8Array([0x50, 0x4b]));
      transport = options!.signal!;
      return {
        ok: true,
        status: 200,
        blob: () => {
          entered();
          return new Promise<Blob>((resolve) => (finish = resolve));
        },
      } as Response;
    });
    vi.stubGlobal('fetch', fetch);
    const controller = new AbortController();
    const pending = downloadExport(document, controller.signal, format);
    await bodyStarted;
    if (interruption === 'abort') controller.abort();
    else if (interruption === 'logout') await logout();
    else if (interruption === 'switch') await login('beta', 'synthetic-password');
    else if (interruption === 'reconnect') {
      fetch.mockRejectedValueOnce(new TypeError('offline'));
      await refreshSession();
      expect(getSessionSnapshot().uncertain).toBe(true);
      await refreshSession();
    } else await refreshSession();
    expect(transport.aborted).toBe(true);
    finish(new Blob(['old workbook']));
    await expect(pending).rejects.toMatchObject({ name: 'AbortError' });
    await vi.advanceTimersByTimeAsync(1000);
    expect(exports).toBe(1);
    expect(URL.createObjectURL).not.toHaveBeenCalled();
    await refreshSession();
    expect(exports).toBe(1);
    await downloadExport(document, undefined, format);
    expect(exports).toBe(2);
    expect(HTMLAnchorElement.prototype.click).toHaveBeenCalledOnce();
  },
);

it.each(['xlsx', 'docx', 'png', 'pptx'] as const)(
  'does not fetch an already cancelled %s request',
  async (format) => {
    const fetch = vi.fn();
    vi.stubGlobal('fetch', fetch);
    await expect(downloadExport(document, AbortSignal.abort(), format)).rejects.toMatchObject({
      name: 'AbortError',
    });
    expect(fetch).not.toHaveBeenCalled();
  },
);

it('surfaces PowerPoint network failure without downloading or retrying', async () => {
  const fetch = vi.fn().mockRejectedValue(new TypeError('offline'));
  vi.stubGlobal('fetch', fetch);
  await expect(downloadExport(document, undefined, 'pptx')).rejects.toThrow('offline');
  await vi.advanceTimersByTimeAsync(2000);
  expect(fetch).toHaveBeenCalledOnce();
  expect(URL.createObjectURL).not.toHaveBeenCalled();
  expect(HTMLAnchorElement.prototype.click).not.toHaveBeenCalled();
});
