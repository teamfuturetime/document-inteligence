import { recordExportEvidence } from './export-evidence';
import { openLibrary, openWorkspace } from './navigation';
import { expect, test } from '@playwright/test';
import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import type { DocumentDetail } from '../src/features/documents/api';
import { checkSourceGeometry } from './source-geometry';
import { checkXlsxDownload } from './xlsx-download';
import { checkDocxDownload } from './docx-download';
import { checkPngDownload } from './png-download';
import { checkPptxDownload } from './pptx-download';

test('native application: seven fields, leading-zero ID, null reload and persisted export', async ({
  page,
}, testInfo) => {
  // This flow includes real OCR plus JSON/XLSX/DOCX/PNG/PPTX exports and native
  // readback. Keep each assertion's timeout, but budget for the full CI workflow.
  test.setTimeout(120_000);
  const filename = 'fixture_001.png';
  await page.goto('/');
  await openWorkspace(page);
  await page.getByLabel('Loại tài liệu').selectOption('don_de_nghi');
  await page
    .getByLabel('PNG/JPG/PDF một trang')
    .setInputFiles(
      fileURLToPath(new URL('../../data/fixtures/images/' + filename, import.meta.url)),
    );
  const uploaded = page.waitForResponse(
    (response) =>
      response.request().method() === 'POST' &&
      new URL(response.url()).pathname === '/api/v1/documents',
  );
  await page.getByRole('button', { name: 'Xử lý', exact: true }).click();
  const accepted = await uploaded;
  expect(accepted.status()).toBe(202);
  const name = page.locator('#field-full_name');
  await expect(name).toBeEnabled({ timeout: 40_000 });
  // Read persisted state through HTTP rather than retaining a DevTools response
  // body that Chromium can evict while the UI starts polling.
  const list = await (await page.request.get('/api/v1/documents')).json();
  const document = list.items.find(
    (item: DocumentDetail) => item.document_type === 'don_de_nghi' && item.filename === filename,
  );
  expect(document).toBeDefined();
  const path = `/api/v1/documents/${document.document_id}`;
  let detail: DocumentDetail = await (await page.request.get(path)).json();
  expect(detail.document_type).toBe('don_de_nghi');
  expect(detail.definitions).toHaveLength(7);
  expect(detail.run.metadata!.prediction_source).toBe('model');
  expect(detail.run.spans!.length).toBeGreaterThan(0);
  const prediction = detail.run.fields;
  await expect(page.locator('#field-invoice_number')).toHaveCount(0);
  await checkSourceGeometry(page, detail, 'full_name', testInfo);

  const review = page.getByRole('region', { name: 'Kiểm tra và sửa kết quả' });
  const saved = () =>
    expect(review.getByRole('status', { name: 'Trạng thái lưu' })).toContainText(
      'Đã lưu nháp trên máy chủ.',
    );
  await name.fill('');
  await review.getByRole('button', { name: 'Lưu nháp', exact: true }).click();
  await saved();
  detail = await (await page.request.get(path)).json();
  expect(detail.review!.fields.full_name).toEqual({ is_reviewed: true, reviewed_value: null });
  expect(detail.review!.effective_data.full_name).toBeNull();
  await expect(
    review.getByRole('button', { name: 'Xác nhận bản lưu', exact: true }),
  ).toBeDisabled();
  await page.reload();
  await openWorkspace(page);
  await openLibrary(page);
  await page
    .getByRole('row')
    .filter({ hasText: filename })
    .getByRole('button', { name: 'Mở tài liệu', exact: true })
    .click();
  await expect(name).toHaveValue('');

  // Manually transcribed from the permitted synthetic image. This scripted
  // review checks UI/persistence; inference never receives these values/gold.
  const visible = {
    full_name: 'Nguyễn Minh An',
    student_id: '00390274',
    date_of_birth: '2005-03-12',
    class_name: 'CNTT-K17',
    faculty: 'Công nghệ thông tin',
    request_content: 'Đề nghị xác nhận đang theo học',
    request_date: '2026-09-20',
  };
  for (const [field, value] of Object.entries(visible))
    await page.locator(`#field-${field}`).fill(value);
  await review.getByRole('button', { name: 'Lưu nháp', exact: true }).click();
  await saved();
  await review.getByRole('button', { name: 'Xác nhận bản lưu', exact: true }).click();
  const exportButton = review.getByRole('button', { name: 'Xuất JSON đã xác nhận', exact: true });
  await expect(exportButton).toBeEnabled();
  const jsonResponse = page.waitForResponse((r) => new URL(r.url()).pathname.endsWith('/export'));
  const downloaded = page.waitForEvent('download');
  await exportButton.click();
  const download = await downloaded;
  const exportPath = await download.path();
  expect(exportPath).not.toBeNull();
  const exported = JSON.parse(await readFile(exportPath!, 'utf8'));
  detail = await (await page.request.get(path)).json();
  expect(exported.document_type).toBe('don_de_nghi');
  expect(exported.document_id).toBe(document.document_id);
  expect(exported.review_status).toBe('confirmed');
  expect(exported.run_id).toBe(detail.run.run_id);
  expect(exported.revision).toBe(detail.review!.revision);
  expect(exported.data).toEqual(visible);
  expect(detail.review!.review_status).toBe('confirmed');
  expect(detail.run.fields).toEqual(prediction);
  await recordExportEvidence(page, testInfo, exported, 'json', await jsonResponse, download);
  await checkXlsxDownload(page, testInfo, exported);
  await checkDocxDownload(page, testInfo, exported);
  await checkPngDownload(page, testInfo, exported);
  await checkPptxDownload(page, testInfo, exported);
  await review.screenshot({ path: testInfo.outputPath('application-review.png') });
  await page.screenshot({ path: testInfo.outputPath('application-confirmed.png'), fullPage: true });

  // Valid persisted content exceeds the real Pillow budget; no transport double.
  const longContent = 'W'.repeat(15980) + ' KẾT_THÚC_139';
  await page.locator('#field-request_content').fill(longContent);
  await review.getByRole('button', { name: 'Lưu nháp', exact: true }).click();
  await saved();
  await review.getByRole('button', { name: 'Xác nhận bản lưu', exact: true }).click();
  const formats = page.getByRole('combobox', { name: 'Định dạng xuất' });
  await formats.selectOption('png');
  const requests: string[] = [];
  const downloads: string[] = [];
  page.on('request', (request) => {
    if (new URL(request.url()).pathname.includes('/export')) requests.push(request.url());
  });
  page.on('download', (download) => downloads.push(download.suggestedFilename()));
  const overflow = page.waitForResponse((response) =>
    new URL(response.url()).pathname.endsWith('/export/png'),
  );
  await page.getByRole('button', { name: 'Xuất PNG đã xác nhận' }).click();
  const rejected = await overflow;
  expect(rejected.status()).toBe(422);
  const envelope = await rejected.json();
  expect(envelope.error.code).toBe('EXPORT_TOO_LARGE');
  const alert = page.getByRole('alert', { name: 'Lỗi xuất tệp' });
  await expect(alert).toBeFocused();
  await expect(alert).toContainText('Chọn Word (DOCX) hoặc Excel (XLSX)');
  await expect(alert).toContainText(envelope.error.request_id);
  await page.waitForTimeout(1100);
  await expect(formats).toHaveValue('png');
  expect(requests).toHaveLength(1);
  expect(downloads).toEqual([]);
  detail = await (await page.request.get(path)).json();
  const history = await (await page.request.get(`${path}/history`)).json();
  expect(
    history.events.filter(
      (event: { action: string; revision: number; changes: { format?: string } }) =>
        event.action === 'exported' &&
        event.revision === detail.review!.revision &&
        event.changes.format === 'png',
    ),
  ).toEqual([]);
  await formats.selectOption('docx');
  await expect(alert).toHaveCount(0);
  expect(requests).toHaveLength(1);
  const manual = page.waitForEvent('download');
  const manualResponse = page.waitForResponse((r) =>
    new URL(r.url()).pathname.endsWith('/export/docx'),
  );
  await page.getByRole('button', { name: 'Xuất Word (DOCX) đã xác nhận' }).click();
  const manualDownload = await manual;
  expect(manualDownload.suggestedFilename()).toBe(
    `document-${detail.document_id}-r${detail.review!.revision}.docx`,
  );
  expect(requests).toHaveLength(2);

  // Same persisted long revision, now downloaded explicitly as PowerPoint through the UI.
  const persisted = await (
    await page.request.get(
      `${path}/export?run_id=${detail.run.run_id}&revision=${detail.review!.revision}`,
    )
  ).json();
  expect(persisted.data.request_content).toBe(longContent);
  await checkDocxDownload(page, testInfo, persisted, 'long-field', {
    response: await manualResponse,
    download: manualDownload,
  });
  const report = await checkPptxDownload(page, testInfo, persisted, 'long-field');
  expect(report.slides).toBeGreaterThan(2);
});
