import { expect, test } from '@playwright/test';
import { fileURLToPath } from 'node:url';
import { openWorkspace } from './navigation';

test('renders PDF page one locally and clears stale previews on replacement or removal', async ({
  page,
}) => {
  await page.goto('/');
  await openWorkspace(page);
  const input = page.getByLabel('PNG/JPG/PDF một trang');
  const pdf = fileURLToPath(
    new URL('../../pipeline/tests/fixtures/pdf/hoa_don_007.pdf', import.meta.url),
  );
  const group = page.getByRole('group', { name: 'Tệp đã chọn' });
  const image = group.getByRole('img', { name: 'Xem trước hoa_don_007.pdf' });
  await input.setInputFiles(pdf);
  await expect(image).toBeVisible();
  const hasInk = await image.evaluate(async (img: HTMLImageElement) => {
    await img.decode();
    const canvas = document.createElement('canvas');
    canvas.width = img.naturalWidth;
    canvas.height = img.naturalHeight;
    const context = canvas.getContext('2d')!;
    context.drawImage(img, 0, 0);
    return context
      .getImageData(0, 0, canvas.width, canvas.height)
      .data.some((v, i) => i % 4 === 0 && v < 200);
  });
  expect(hasInk).toBe(true);
  const pdfWorkers = () => page.workers().filter((worker) => worker.url().includes('pdf.worker'));
  await expect.poll(pdfWorkers).toHaveLength(0);
  await input.setInputFiles({
    name: 'broken.pdf',
    mimeType: 'application/pdf',
    buffer: Buffer.from('invalid'),
  });
  await expect(group.getByText('Không thể xem trước PDF.')).toBeVisible();
  await expect(image).toHaveCount(0);
  await input.setInputFiles(pdf);
  await group.getByRole('button', { name: 'Bỏ tệp đã chọn' }).click();
  await expect(group).toHaveCount(0);
  await input.setInputFiles(pdf);
  await expect(image).toBeVisible();
  await expect.poll(pdfWorkers).toHaveLength(0);
});
