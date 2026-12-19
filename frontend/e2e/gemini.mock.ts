import { expect, test } from '@playwright/test';
import { fileURLToPath } from 'node:url';
import { readFile } from 'node:fs/promises';
import { openWorkspace } from './navigation';

test('Google mock without Tesseract: consent, decimal quantity, persisted rows and v2 JSON', async ({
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
  await page.getByRole('checkbox', { name: /Tôi xác nhận/ }).check();
  const submit = page.getByRole('button', { name: 'Tải lên và nhận dạng', exact: true });
  await expect(submit).toBeDisabled();
  await page.getByRole('checkbox', { name: /Tôi đồng ý gửi/ }).check();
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
  const formats = page.getByRole('combobox', { name: 'Định dạng xuất' });
  await expect(formats).toHaveValue('json');
  await expect(formats.getByRole('option')).toHaveText(['JSON']);
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Xuất JSON đã xác nhận' }).click();
  const file = await download;
  const artifact = JSON.parse(await readFile(await file.path(), 'utf8'));
  expect(file.suggestedFilename()).toBe(
    `document-${artifact.document_id}-r${artifact.revision}.json`,
  );
  expect(artifact.schema_version).toBe('2.0.0');
  expect(artifact.data.items).toHaveLength(1);
  expect(artifact.data.items[0]).toMatchObject({ quantity: '1.5', product_code: null });
});
