import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { refreshSession } from '../../lib/session';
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

it('registers JSON first and Excel with canonical extensions only', () => {
  expect(exportFormats.map((item) => item.value)).toEqual(['json', 'xlsx']);
  expect(exportFilename('000133', 2, 'xlsx')).toBe('document-000133-r2.xlsx');
  expect(() => exportFilename('000133', 2, 'docx' as ExportFormat)).toThrow();
  expect(() => exportFilename('../private', 2, 'xlsx')).toThrow();
});

it.each(['json', 'xlsx'] as const)(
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
    const suffix = format === 'json' ? '' : '/xlsx';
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
  const fetch = vi.fn(async (_path: string) => new Response('{}'));
  vi.stubGlobal('fetch', fetch);
  await downloadExport(document);
  expect(fetch.mock.calls[0][0]).toContain('/export?');
});
