import { resolve } from 'node:path';
import { recordExportEvidence } from './export-evidence';
import { expect, type Page, type TestInfo } from '@playwright/test';
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import type { components } from '../src/lib/api.generated';

type Artifact = components['schemas']['ProductExportArtifact'];
const root = resolve(
  process.env.DOCINTEL_ACCEPTANCE_APP_ROOT || fileURLToPath(new URL('../..', import.meta.url)),
);
const decode = `
import json, sys
from PIL import Image
with Image.open(sys.argv[1]) as image:
    assert image.format == "PNG"
    image.load()
    width, height = image.size
    assert width == 1600 and 0 < height <= 10000 and width * height <= 16000000
    assert image.mode == "RGB"
    for top in range(0, height, 1500):
        image.crop((0, top, width, min(top + 1600, height))).save(sys.argv[1] + f".{top}.png")
    print(json.dumps({"width":width,"height":height,"pixels":width*height,"mode":image.mode}))
`;

/** Real backend/Pillow bytes; inference provenance is defined by the calling suite. */
export async function checkPngDownload(page: Page, testInfo: TestInfo, artifact: Artifact) {
  const requests: string[] = [];
  const record = (request: import('@playwright/test').Request) => {
    if (new URL(request.url()).pathname.includes('/export')) requests.push(request.url());
  };
  page.on('request', record);
  try {
    await page.getByRole('combobox', { name: 'Định dạng xuất' }).selectOption('png');
    await expect(page.getByText(/PNG là phiếu kết quả từ dữ liệu đã xác nhận/)).toBeVisible();
    expect(requests).toEqual([]);
    const button = page.getByRole('button', { name: 'Xuất PNG đã xác nhận', exact: true });
    const responseEvent = page.waitForResponse((r) =>
      new URL(r.url()).pathname.endsWith('/export/png'),
    );
    const downloadEvent = page.waitForEvent('download');
    await button.click();
    const [response, download] = await Promise.all([responseEvent, downloadEvent]);
    expect(response.status()).toBe(200);
    expect(response.headers()['content-type']).toBe('image/png');
    expect(response.headers()['cache-control']).toBe('no-store');
    expect(response.headers()['x-content-type-options']).toBe('nosniff');
    expect(response.headers()['x-request-id']).toBeTruthy();
    const url = new URL(response.url());
    expect(url.pathname).toBe(`/api/v1/documents/${artifact.document_id}/export/png`);
    expect(url.searchParams.get('run_id')).toBe(artifact.run_id);
    expect(url.searchParams.get('revision')).toBe(String(artifact.revision));
    expect(download.suggestedFilename()).toBe(
      `document-${artifact.document_id}-r${artifact.revision}.png`,
    );
    const path = testInfo.outputPath('confirmed-download.png');
    await download.saveAs(path);
    const bytes = await readFile(path);
    expect(bytes.subarray(0, 8)).toEqual(Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]));
    const dimensions = JSON.parse(
      execFileSync(
        process.platform === 'win32' ? 'uv.exe' : 'uv',
        ['run', '--project', 'backend', '--locked', 'python', '-c', decode, path],
        { cwd: root, encoding: 'utf8', windowsHide: true },
      ),
    );
    // Persisted snapshot is retained for mapping/visual comparison; decode alone proves no text fidelity.
    await writeFile(testInfo.outputPath('png-persisted.json'), JSON.stringify(artifact, null, 2));
    const history = await (
      await page.request.get(`/api/v1/documents/${artifact.document_id}/history`)
    ).json();
    const receipt = history.events.find(
      (event: { action: string; changes: { format?: string } }) =>
        event.action === 'exported' && event.changes.format === 'png',
    );
    expect(receipt).toBeDefined();
    await writeFile(
      testInfo.outputPath('png-download.json'),
      JSON.stringify(
        {
          document_id: artifact.document_id,
          run_id: artifact.run_id,
          revision: artifact.revision,
          filename: download.suggestedFilename(),
          request_id: response.headers()['x-request-id'],
          sha256: createHash('sha256').update(bytes).digest('hex'),
          ...dimensions,
          receipt,
        },
        null,
        2,
      ),
    );
    expect(requests).toHaveLength(1);
    await recordExportEvidence(page, testInfo, artifact, 'png', response, download);
    await expect(button).toBeFocused();
  } finally {
    page.off('request', record);
  }
}
