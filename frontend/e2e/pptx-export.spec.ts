import { expect, test } from '@playwright/test';
import readiness from '../../contracts/examples/readiness-ready.json' with { type: 'json' };
import { capabilities, processedDocument } from './error-fixture';
import { openLibrary, openWorkspace } from './navigation';

// Explicit HTTP doubles exercise browser interaction and cancellation, not PPTX rendering.
for (const width of [1280, 390]) {
  test(`PowerPoint (PPTX) keyboard conflict, server failure and manual retry at ${width}px (HTTP doubles)`, async ({
    page,
  }, testInfo) => {
    await page.setViewportSize({ width, height: 850 });
    await page.emulateMedia({ colorScheme: width === 390 ? 'dark' : 'light' });
    const document = processedDocument();
    document.review!.review_status = 'confirmed';
    document.review!.effective_data.seller_name = 'Đơn vị mẫu';
    let exports = 0;
    let release!: () => void;
    await page.route('**/api/v1/**', async (route) => {
      const path = new URL(route.request().url()).pathname;
      let value: unknown = document;
      if (path.endsWith('/auth/session')) value = { mode: 'local', user: null, csrf_token: null };
      else if (path.endsWith('/readiness')) value = readiness;
      else if (path.endsWith('/capabilities')) value = capabilities;
      else if (path.endsWith('/document-schemas')) value = [];
      else if (path.endsWith('/insights')) value = { documents: 1 };
      else if (path.endsWith('/history')) value = { runs: [], events: [] };
      else if (path.endsWith('/documents'))
        value = { items: [document], total: 1, offset: 0, limit: 10 };
      else if (path.includes('/export')) {
        exports++;
        expect(path).toBe(`/api/v1/documents/${document.document_id}/export/pptx`);
        expect(new URL(route.request().url()).searchParams.toString()).toBe(
          'run_id=new&revision=1',
        );
        if (exports < 3)
          return route.fulfill({
            status: exports === 1 ? 409 : 500,
            json: {
              error: {
                code: exports === 1 ? 'REVISION_CONFLICT' : 'INTERNAL_ERROR',
                message: exports === 1 ? 'Bản lưu đã thay đổi.' : 'Không tạo được tệp.',
                request_id: `pptx-${exports}`,
              },
            },
          });
        await new Promise<void>((resolve) => (release = resolve));
        return route.fulfill({
          contentType: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
          body: Buffer.from([80, 75, 0, 255, 17]),
        });
      }
      await route.fulfill({ json: value });
    });
    await page.goto('/');
    await openWorkspace(page);
    await openLibrary(page);
    await page.getByRole('button', { name: 'Mở tài liệu' }).click();
    const format = page.getByRole('combobox', { name: 'Định dạng xuất' });
    await expect(format).toHaveValue('json');
    await format.focus();
    if (process.platform === 'darwin') await page.keyboard.type('po');
    else await page.keyboard.press('End');
    await expect(format).toHaveValue('pptx');
    expect(exports).toBe(0);
    await expect(page.getByText(/PowerPoint là báo cáo chỉnh sửa được/)).toBeVisible();
    const controls = page.getByRole('group', { name: 'Xuất tệp' });
    expect(await controls.evaluate((element) => element.scrollWidth <= element.clientWidth)).toBe(
      true,
    );
    await controls.screenshot({ path: testInfo.outputPath('pptx-controls.png') });
    await page.keyboard.press('Tab');
    await expect(
      page.getByRole('button', { name: 'Xuất PowerPoint (PPTX) đã xác nhận' }),
    ).toBeFocused();
    const downloads: string[] = [];
    page.on('download', (download) => downloads.push(download.suggestedFilename()));
    await page.keyboard.press('Enter');
    const alert = page.getByRole('alert', { name: 'Lỗi xuất tệp' });
    await expect(alert).toBeFocused();
    await expect(alert).toContainText('REVISION_CONFLICT');
    await expect(alert).not.toContainText('PNG');
    await expect(alert).not.toContainText('Excel');
    await expect(alert).toContainText('pptx-1');
    await page.waitForTimeout(1100);
    expect(exports).toBe(1);
    expect(downloads).toEqual([]);
    await expect(format).toHaveValue('pptx');
    await page.getByRole('button', { name: 'Thử xuất lại PowerPoint (PPTX)' }).focus();
    await page.keyboard.press('Space');
    await expect(alert).toContainText('INTERNAL_ERROR');
    await expect(alert).toContainText('pptx-2');
    await expect(alert).not.toContainText('pptx-1');
    await expect(alert).not.toContainText('Chọn Word');
    const downloadEvent = page.waitForEvent('download');
    await page.getByRole('button', { name: 'Thử xuất lại PowerPoint (PPTX)' }).click();
    await expect.poll(() => exports).toBe(3);
    await expect(format).toBeDisabled();
    await expect(page.getByRole('button', { name: 'Đang tải tệp…' })).toBeDisabled();
    release();
    const download = await downloadEvent;
    expect(download.suggestedFilename()).toBe(`document-${document.document_id}-r1.pptx`);
    const bytes: Buffer[] = [];
    for await (const chunk of (await download.createReadStream())!) bytes.push(Buffer.from(chunk));
    expect(Buffer.concat(bytes)).toEqual(Buffer.from([80, 75, 0, 255, 17]));
    await expect(
      page.getByRole('button', { name: 'Xuất PowerPoint (PPTX) đã xác nhận' }),
    ).toBeFocused();
    expect(exports).toBe(3);
  });
}

test('PowerPoint (PPTX) late response is discarded after session verification with no replay (HTTP doubles)', async ({
  page,
}) => {
  const document = processedDocument();
  document.review!.review_status = 'confirmed';
  let exports = 0;
  let release!: () => void;
  await page.route('**/api/v1/**', async (route) => {
    const path = new URL(route.request().url()).pathname;
    let value: unknown = document;
    if (path.endsWith('/auth/session')) value = { mode: 'local', user: null, csrf_token: null };
    else if (path.endsWith('/readiness')) value = readiness;
    else if (path.endsWith('/capabilities')) value = capabilities;
    else if (path.endsWith('/document-schemas')) value = [];
    else if (path.endsWith('/insights')) value = { documents: 1 };
    else if (path.endsWith('/history')) value = { runs: [], events: [] };
    else if (path.endsWith('/documents'))
      value = { items: [document], total: 1, offset: 0, limit: 10 };
    else if (path.endsWith('/export/pptx')) {
      exports++;
      await new Promise<void>((resolve) => (release = resolve));
      await route.fulfill({
        contentType: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
        body: Buffer.from([80, 75]),
      });
      return;
    }
    await route.fulfill({ json: value });
  });
  const downloads: string[] = [];
  page.on('download', (download) => downloads.push(download.suggestedFilename()));
  await page.goto('/');
  await openWorkspace(page);
  await openLibrary(page);
  await page.getByRole('button', { name: 'Mở tài liệu' }).click();
  await page.getByRole('combobox', { name: 'Định dạng xuất' }).selectOption('pptx');
  await page.getByRole('button', { name: 'Xuất PowerPoint (PPTX) đã xác nhận' }).click();
  await expect.poll(() => exports).toBe(1);
  await page.evaluate(async () => {
    const path = '/src/lib/session.ts';
    await (await import(path)).refreshSession();
  });
  release();
  await page.waitForTimeout(1200);
  expect(downloads).toEqual([]);
  expect(exports).toBe(1);
  await expect(page.getByRole('alert', { name: 'Lỗi xuất tệp' })).toHaveCount(0);
});
