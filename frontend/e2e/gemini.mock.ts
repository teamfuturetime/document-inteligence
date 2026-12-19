import { expect, test } from '@playwright/test';
import { fileURLToPath } from 'node:url';
import { readFile } from 'node:fs/promises';
import { openWorkspace } from './navigation';

test('Google mock without Tesseract: direct send, decimal quantity, persisted rows and v2 JSON', async ({
  page,
}) => {
  await page.goto('/');
  await openWorkspace(page);
  await expect(page.getByLabel('Chế độ OCR')).toHaveValue('gemini');
  await page
    .getByLabel('PNG/JPG/PDF một trang')
    .setInputFiles(
      fileURLToPath(new URL('../../data/gemini-invoices/images/HD04.png', import.meta.url)),
    );
  const submit = page.getByRole('button', { name: 'Gửi đến Google để nhận dạng', exact: true });
  await expect(submit).toBeEnabled();
  await submit.click();
  await expect(page.getByLabel('Số lượng dòng 1')).toHaveValue('1.5');
  await page.getByLabel('Mã hàng dòng 1').fill('');
  await page.getByRole('button', { name: /Thêm dòng/ }).click();
  await page.getByLabel('Tên hàng dòng 2').fill('Mẫu');
  await page.getByRole('button', { name: 'Xóa dòng 2' }).click();
  await expect(page.getByText('Đã lưu nháp trên máy chủ.')).toBeVisible();
  await page.getByRole('button', { name: 'Tải bản mới nhất' }).click();
  await expect(page.getByLabel('Mã hàng dòng 1', { exact: true })).toHaveValue('');
  await page.getByRole('button', { name: 'Xác nhận bản lưu', exact: true }).click();
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Xuất JSON đã xác nhận' }).click();
  const artifact = JSON.parse(await readFile(await (await download).path(), 'utf8'));
  expect(artifact.schema_version).toBe('2.0.0');
  expect(artifact.data.items).toHaveLength(1);
  expect(artifact.data.items[0]).toMatchObject({ quantity: '1.5', product_code: null });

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
  await page.getByRole('button', { name: 'Gửi lại đến Google' }).click();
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
