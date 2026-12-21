import { expect, type Download, type Page, type Response, type TestInfo } from '@playwright/test';
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import type { components } from '../src/lib/api.generated';

type Artifact = components['schemas']['ProductExportArtifact'];
type Format = 'json' | 'xlsx' | 'docx' | 'png' | 'pptx';
const root = fileURLToPath(new URL('../..', import.meta.url));
const mime = {
  json: 'application/json',
  xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  png: 'image/png',
  pptx: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
};
const git = (cwd: string, args: string[]) =>
  execFileSync('git', args, { cwd, encoding: 'utf8', windowsHide: true }).trim();

/** Sidecar only: never sends another export, retries, writes review data or handles credentials. */
export async function recordExportEvidence(
  page: Page,
  info: TestInfo,
  artifact: Artifact,
  format: Format,
  response: Response,
  download: Download,
  sample = 'confirmed',
) {
  const appRoot = resolve(process.env.DOCINTEL_ACCEPTANCE_APP_ROOT || root);
  const filename = `document-${artifact.document_id}-r${artifact.revision}.${format}`;
  const path = info.outputPath(`${sample}-download.${format}`);
  await download.saveAs(path);
  const bytes = await readFile(path);
  expect(bytes.length).toBeGreaterThan(0);
  expect(download.suggestedFilename()).toBe(filename);
  expect(response.status()).toBe(200);
  const headers = response.headers();
  expect(headers['content-type'].split(';')[0]).toBe(mime[format]);
  expect(headers['content-disposition']).toBe(`attachment; filename="${filename}"`);
  expect(headers['cache-control']).toBe('no-store');
  // export-api.md preserves legacy JSON/no-store; nosniff is published for the binary route.
  if (format !== 'json') expect(headers['x-content-type-options']).toBe('nosniff');
  expect(headers['x-request-id']).toBeTruthy();
  const url = new URL(response.url());
  const endpoint = format === 'json' ? 'export' : `export/${format}`;
  expect(url.pathname).toBe(`/api/v1/documents/${artifact.document_id}/${endpoint}`);
  expect(url.searchParams.toString()).toBe(
    new URLSearchParams({
      run_id: artifact.run_id,
      revision: String(artifact.revision),
    }).toString(),
  );
  if (format === 'json') {
    expect(JSON.parse(bytes.toString('utf8'))).toEqual(artifact);
    execFileSync(
      process.platform === 'win32' ? 'uv.exe' : 'uv',
      [
        'run',
        '--project',
        'backend',
        '--locked',
        'python',
        '-c',
        'from pathlib import Path; import sys; from docintel.domain.documents import ProductExportArtifact; ProductExportArtifact.model_validate_json(Path(sys.argv[1]).read_bytes())',
        path,
      ],
      { cwd: appRoot, encoding: 'utf8', windowsHide: true },
    );
  }
  const historyResponse = await page.request.get(
    `/api/v1/documents/${artifact.document_id}/history`,
  );
  expect(historyResponse.status()).toBe(200);
  const history = await historyResponse.json();
  const receipts = history.events.filter(
    (event: { action: string; run_id: string; revision: number; changes: { format?: string } }) =>
      event.action === 'exported' &&
      event.run_id === artifact.run_id &&
      event.revision === artifact.revision &&
      event.changes.format === format,
  );
  expect(receipts).toHaveLength(1);
  const appSha = git(appRoot, ['rev-parse', 'HEAD']);
  const harnessSha = git(root, ['rev-parse', 'HEAD']);
  await writeFile(
    info.outputPath(`${sample}-evidence-${format}.json`),
    JSON.stringify(
      {
        sample: info.title,
        format,
        filename,
        sha256: createHash('sha256').update(bytes).digest('hex'),
        bytes: bytes.length,
        document_id: artifact.document_id,
        run_id: artifact.run_id,
        revision: artifact.revision,
        canonical: artifact,
        canonical_source: sample === 'confirmed' ? 'ui-json' : 'separate-json-request',
        request_id: headers['x-request-id'],
        transport_headers: Object.fromEntries(
          [
            'content-type',
            'content-disposition',
            'cache-control',
            'x-content-type-options',
            'x-request-id',
          ].map((key) => [key, headers[key] ?? null]),
        ),
        requested_at: new Date(response.request().timing().startTime).toISOString(),
        completed_at: new Date().toISOString(),
        receipt: receipts[0],
        receipt_semantics: 'server_generation_event_not_browser_save_ack',
        track:
          process.env.DOCINTEL_ACCEPTANCE_TRACK ||
          (info.file.endsWith('gemini.mock.ts')
            ? 'google-synthetic-transport'
            : 'native-tesseract'),
        app_checkout_sha: appSha,
        app_source_dirty: Boolean(git(appRoot, ['status', '--porcelain'])),
        harness_sha: harnessSha,
        harness_dirty: Boolean(git(root, ['status', '--porcelain'])),
        node: process.versions.node,
        browser: page.context().browser()?.version(),
        scope: 'preliminary_unless_separately_verified_integrated_main',
      },
      null,
      2,
    ),
  );
}
