import { recordExportEvidence } from './export-evidence';
import { expect, test } from '@playwright/test';
import { fileURLToPath } from 'node:url';
import { readFile } from 'node:fs/promises';
import { openIntroduction, openWorkspace, openLibrary } from './navigation';
import { checkXlsxDownload } from './xlsx-download';
import { checkDocxDownload } from './docx-download';
import { checkPngDownload } from './png-download';
import { checkPptxDownload } from './pptx-download';

test('Google mock without Tesseract: direct send, decimal quantity, persisted rows and v2 JSON', async ({
  page,
}, testInfo) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Xử lý tài liệu' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Mẫu minh họa' })).toHaveCount(0);
  await openIntroduction(page);
  const stats = page.getByRole('region', { name: 'Thống kê tài liệu' });
  await expect(stats).toBeVisible();
  await expect(page.locator('body')).not.toContainText(/google|gemini|gemma/i);
  await openWorkspace(page);
  await expect(stats).toHaveCount(0);
  await expect(page.getByRole('radio', { name: 'Server' })).toBeChecked();
  await page
    .getByLabel('PNG/JPG/PDF một trang')
    .setInputFiles(
      fileURLToPath(new URL('../../data/gemini-invoices/images/HD04.png', import.meta.url)),
    );
  const submit = page.getByRole('button', { name: 'Xử lý', exact: true });
  await expect(submit).toBeEnabled();
  await submit.click();
  await expect(page.getByLabel('Số lượng dòng 1')).toHaveValue('1.5');
  const history = page.locator('.history-panel summary');
  await history.click();
  await expect(page.getByRole('table', { name: 'Các lần xử lý của tài liệu' })).toContainText(
    'Server · gemini-browser-mock',
  );
  await expect(page.locator('.document-detail > .panel-heading')).toContainText(
    'Server · gemini-browser-mock',
  );
  await history.click();
  await expect(page.locator('.upload-panel')).toBeHidden();
  await page.getByRole('button', { name: 'Thêm tài liệu' }).click();
  const upload = await page.locator('.upload-panel').boundingBox();
  const review = await page.locator('.document-detail').boundingBox();
  await expect(page.locator('.document-list')).toHaveCount(0);
  if (!upload || !review) throw new Error('Thiếu khu vực xử lý tài liệu');
  expect(upload.y + upload.height).toBeLessThanOrEqual(review.y);

  await page.getByLabel('Mã hàng dòng 1').fill('');
  await page.getByRole('button', { name: /Thêm dòng/ }).click();
  await page.getByLabel('Tên hàng dòng 2').fill('Mẫu');
  await page.getByRole('button', { name: 'Xóa dòng 2' }).click();
  await page.getByLabel('Số lượng dòng 1').fill('0001.25000000');
  for (const line of [2, 3]) {
    await page.getByRole('button', { name: /Thêm dòng/ }).click();
    await page.getByLabel(`Mã hàng dòng ${line}`).fill('000DUP');
    await page.getByLabel(`Tên hàng dòng ${line}`).fill(`Hàng mẫu Ánh ${line} & <Unicode>`);
    await page.getByLabel(`Số lượng dòng ${line}`).fill('0');
    await page.getByLabel(`Giảm giá dòng ${line}`, { exact: true }).fill('0');
  }
  await expect(page.getByText('Đã lưu nháp trên máy chủ.')).toBeVisible();
  await page.getByRole('button', { name: 'Tải bản mới nhất' }).click();
  await expect(page.getByLabel('Mã hàng dòng 1', { exact: true })).toHaveValue('');
  await page.getByRole('button', { name: 'Xác nhận bản lưu', exact: true }).click();
  const formats = page.getByRole('combobox', { name: 'Định dạng xuất' });
  await expect(formats).toHaveValue('json');
  await expect(formats.getByRole('option')).toHaveText([
    'JSON',
    'Excel (XLSX)',
    'Word (DOCX)',
    'PNG',
    'PowerPoint (PPTX)',
  ]);
  const jsonResponse = page.waitForResponse((r) => new URL(r.url()).pathname.endsWith('/export'));
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Xuất JSON đã xác nhận' }).click();
  const file = await download;
  const artifact = JSON.parse(await readFile(await file.path(), 'utf8'));
  expect(file.suggestedFilename()).toBe(
    `document-${artifact.document_id}-r${artifact.revision}.json`,
  );
  expect(artifact.schema_version).toBe('2.0.0');
  expect(artifact.data.items).toHaveLength(3);
  expect(artifact.data.items[0]).toMatchObject({ quantity: '0001.25000000', product_code: null });
  expect(
    artifact.data.items
      .slice(1)
      .map((item: { product_code: string; quantity: string }) => [
        item.product_code,
        item.quantity,
      ]),
  ).toEqual([
    ['000DUP', '0'],
    ['000DUP', '0'],
  ]);
  await recordExportEvidence(page, testInfo, artifact, 'json', await jsonResponse, file);
  await checkXlsxDownload(page, testInfo, artifact);
  await checkDocxDownload(page, testInfo, artifact);
  await checkPngDownload(page, testInfo, artifact);
  await checkPptxDownload(page, testInfo, artifact);

  const dialogs: string[] = [];
  page.on('dialog', async (dialog) => {
    dialogs.push(dialog.type());
    await dialog.dismiss();
  });
  const retry = page.waitForResponse(
    (response) =>
      response.url().endsWith('/documents/' + artifact.document_id + '/runs') &&
      response.request().method() === 'POST',
  );
  await page.getByRole('button', { name: 'Xử lý lại' }).click();
  const response = await retry;
  expect(dialogs).toEqual([]);
  expect(response.status()).toBe(202);
  expect(response.request().postDataJSON()).toEqual({
    expected_run_id: artifact.run_id,
    provider: 'gemini',
    send_to_google: true,
  });
  expect((await response.json()).run.run_id).not.toBe(artifact.run_id);
});

test('Local and Server switch by click and keyboard on mobile', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.emulateMedia({ reducedMotion: 'no-preference' });
  await page.goto('/');
  await openWorkspace(page);
  const group = page.getByRole('radiogroup', { name: 'Nơi xử lý' });
  const local = group.getByRole('radio', { name: 'Local' });
  const server = group.getByRole('radio', { name: 'Server' });
  await expect(group).toBeInViewport();
  await expect(server).toBeChecked();
  const offset = () =>
    group.evaluate((element) => {
      const style = getComputedStyle(element, '::before');
      return new DOMMatrix(style.transform === 'none' ? undefined : style.transform).m41;
    });
  const width = await local.evaluate((input) => input.getBoundingClientRect().width);
  expect(width).toBeGreaterThanOrEqual(44);
  await expect.poll(offset).toBeCloseTo(width);
  await local.click();
  await expect(local).toBeChecked();
  await expect.poll(offset).toBe(0);
  await local.press('ArrowRight');
  await expect(server).toBeFocused();
  await expect(server).toBeChecked();
  await expect.poll(offset).toBeCloseTo(width);
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await server.press('ArrowLeft');
  await expect(local).toBeChecked();
  expect(await offset()).toBe(0);
});

test('Invoice review keeps source, sections and export reachable at each width', async ({
  page,
}) => {
  await page.goto('/');
  await openWorkspace(page);
  await page
    .getByLabel('PNG/JPG/PDF một trang')
    .setInputFiles(
      fileURLToPath(new URL('../../data/gemini-invoices/images/HD04.png', import.meta.url)),
    );
  await page.getByRole('button', { name: 'Xử lý', exact: true }).click();
  const quantity = page.getByLabel('Số lượng dòng 1', { exact: true });
  await expect(quantity).toHaveValue('1.5');
  const nav = page.getByRole('navigation', { name: 'Đi đến phần trích xuất' });
  const menu = nav.getByLabel('Đi đến mục');
  for (const width of [1440, 1024, 768, 390, 320]) {
    await page.setViewportSize({ width, height: 850 });
    async function jump(key: string, name: string) {
      if (await menu.isVisible()) await menu.selectOption(key);
      else await nav.getByRole('button', { name, exact: true }).click();
    }
    await jump('invoice-items', 'Hàng hóa');
    await expect(page.getByRole('heading', { name: /Hàng hóa/ })).toBeFocused();
    await expect(quantity).toBeInViewport();
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(
      true,
    );
    expect(
      await page.locator('.invoice-products').evaluate((e) => e.scrollWidth <= e.clientWidth),
    ).toBe(true);
    await quantity.focus();
    await expect(page.locator('.evidence-focus')).toContainText('Số lượng dòng 1');
    if (width <= 1100) {
      await nav.getByRole('button', { name: 'Ảnh gốc' }).click();
      await expect(page.locator('.source-panel')).toBeFocused();
      await page.getByRole('button', { name: 'Về kết quả' }).click();
      await expect(quantity).toBeFocused();
    }
    await jump('finish', 'Xác nhận và xuất');
    await expect(page.getByLabel('Định dạng xuất')).toBeInViewport();
  }
});
test('open an invoice from the library and return to the filtered list', async ({
  page,
}, testInfo) => {
  await page.goto('/');
  await openWorkspace(page);
  await page
    .getByLabel('PNG/JPG/PDF một trang')
    .setInputFiles(
      fileURLToPath(new URL('../../data/gemini-invoices/images/HD04.png', import.meta.url)),
    );
  await page.getByRole('button', { name: 'Xử lý', exact: true }).click();
  await expect(page.getByLabel('Số lượng dòng 1', { exact: true })).toHaveValue('1.5');
  await openLibrary(page);
  await page.getByRole('searchbox').fill('hd04');
  const open = page.getByRole('button', { name: 'Mở tài liệu' }).first();
  await expect(open).toBeVisible();
  for (const width of [1440, 768, 390, 320]) {
    await page.setViewportSize({ width, height: 900 });
    await expect(open).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(
      true,
    );
    await page.screenshot({
      path: testInfo.outputPath('library-' + width + '.png'),
      fullPage: true,
    });
  }
  await open.click();
  await expect(page.getByLabel('Số lượng dòng 1', { exact: true })).toHaveValue('1.5');
  await openLibrary(page);
  await expect(page.getByRole('searchbox')).toHaveValue('hd04');
  await page.getByRole('button', { name: 'Tài liệu mới' }).click();
  await expect(page.locator('.document-detail')).toHaveCount(0);
  await expect(page.locator('.upload-panel')).toBeVisible();
});

test('explicit upload and reprocessing use independently selected models', async ({ page }) => {
  await page.goto('/');
  await openWorkspace(page);
  const upload = page.locator('.upload-panel');
  await upload.getByRole('button', { name: /Model:/ }).click();
  await upload.getByText('gemini-browser-alternate', { exact: true }).click();
  await page
    .getByLabel('PNG/JPG/PDF một trang')
    .setInputFiles(
      fileURLToPath(new URL('../../data/gemini-invoices/images/HD04.png', import.meta.url)),
    );
  const sent = page.waitForRequest(
    (r) => r.method() === 'POST' && new URL(r.url()).pathname === '/api/v1/documents',
  );
  await upload.getByRole('button', { name: 'Xử lý', exact: true }).click();
  expect(new URL((await sent).url()).searchParams.get('model')).toBe('gemini-browser-alternate');
  await expect(page.getByLabel('Số lượng dòng 1')).toHaveValue('1.5');
  const retry = page.locator('.reprocess-panel');
  await retry.getByRole('button', { name: /Model: gemini-browser-alternate/ }).click();
  await retry.getByText('gemini-browser-mock', { exact: true }).click();
  const rerun = page.waitForRequest((r) => r.method() === 'POST' && r.url().endsWith('/runs'));
  await page.getByRole('button', { name: 'Xử lý lại', exact: true }).click();
  expect((await rerun).postDataJSON()).toMatchObject({
    model: 'gemini-browser-mock',
    provider: 'gemini',
    send_to_google: true,
  });
  await expect(page.locator('.document-detail > .panel-heading')).toContainText(
    'Server · gemini-browser-mock',
  );
  await expect(page.getByLabel('Số lượng dòng 1')).toHaveValue('1.5');
  await page.locator('.history-panel summary').click();
  const history = page.getByRole('table', { name: 'Các lần xử lý của tài liệu' });
  await expect(history).toContainText('Server · gemini-browser-alternate');
  await expect(history).toContainText('Server · gemini-browser-mock');
});
