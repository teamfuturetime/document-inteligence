import { expect, test } from '@playwright/test';
import { fileURLToPath } from 'node:url';
import { readFile } from 'node:fs/promises';
import { openWorkspace } from './navigation';
test('Live Google HD10: consent, review, confirmation and exported values', async ({ page }) => {
  await page.goto('/');
  await openWorkspace(page);
  await expect(page.getByLabel('Chế độ OCR')).toHaveValue('gemini');
  await page
    .getByLabel('PNG/JPG/PDF một trang')
    .setInputFiles(
      fileURLToPath(new URL('../../data/gemini-invoices/images/HD10.png', import.meta.url)),
    );
  await page.getByRole('checkbox', { name: /Tôi xác nhận/ }).check();
  await page.getByRole('checkbox', { name: /Tôi đồng ý gửi/ }).check();
  await page.getByRole('button', { name: 'Tải lên và nhận dạng', exact: true }).click();
  await expect(page.getByLabel('Số lượng dòng 2')).toBeVisible({ timeout: 200000 });
  await page.getByRole('button', { name: 'Xác nhận bản lưu', exact: true }).click();
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Xuất JSON đã xác nhận' }).click();
  const artifact = JSON.parse(await readFile(await (await download).path(), 'utf8'));
  const result = await page.request.get('/api/v1/documents/' + artifact.document_id);
  const { run } = await result.json();
  console.log(run.metadata.model, run.metadata.prompt_version, run.metadata.usage);
  const reference = JSON.parse(
    await readFile(
      new URL('../../data/gemini-invoices/expected/HD10.json', import.meta.url),
      'utf8',
    ),
  );
  expect(artifact.schema_version).toBe('2.0.0');
  expect(artifact.data).toEqual(reference.data);
});
