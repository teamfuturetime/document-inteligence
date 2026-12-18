import { expect, type Page, type TestInfo } from '@playwright/test';
import type { DocumentDetail } from '../src/features/documents/api';

export async function checkSourceGeometry(
  page: Page,
  detail: DocumentDetail,
  fieldId: string,
  testInfo: TestInfo,
) {
  const label = detail.definitions.find((field) => field.field_id === fieldId)!.label;
  const field = detail.run.fields!.find((field) => field.field_id === fieldId)!;
  const spans = detail.run.spans!.filter((span) => field.evidence_span_ids.includes(span.span_id));
  expect(spans.length).toBeGreaterThan(0);
  const source = page.getByRole('region', { name: 'Đối chiếu ảnh nguồn' });
  const zoomSelect = source.getByRole('combobox', { name: 'Thu phóng' });
  const preview = source.getByRole('img', { name: `Ảnh nguồn ${detail.filename}` });
  const evidence = source.getByRole('img', { name: `Bằng chứng OCR: ${label}`, exact: true });
  await expect(preview).toBeVisible();
  await expect
    .poll(() => preview.evaluate((img: HTMLImageElement) => [img.naturalWidth, img.naturalHeight]))
    .toEqual([detail.image_width, detail.image_height]);
  await expect(evidence).toHaveAttribute(
    'viewBox',
    `0 0 ${detail.image_width} ${detail.image_height}`,
  );
  await expect(evidence.locator('rect')).toHaveCount(spans.length);
  for (const width of [1280, 390]) {
    await page.setViewportSize({ width, height: 850 });
    await zoomSelect.selectOption('1');
    const baseline = await preview.boundingBox();
    expect(baseline).not.toBeNull();
    expect(baseline!.width).toBeGreaterThan(0);
    expect(baseline!.height).toBeGreaterThan(0);
    for (const zoom of [1, 1.5, 2]) {
      await zoomSelect.selectOption(String(zoom));
      const imageBox = await preview.boundingBox();
      const overlay = await evidence.boundingBox();
      expect(imageBox).not.toBeNull();
      expect(overlay).not.toBeNull();
      // A raster/SVG pair that stays aligned while zoom does nothing must fail.
      expect(imageBox!.width).toBeCloseTo(baseline!.width * zoom, 0);
      expect(imageBox!.height).toBeCloseTo(baseline!.height * zoom, 0);
      for (const axis of ['x', 'y', 'width', 'height'] as const)
        expect(overlay![axis]).toBeCloseTo(imageBox![axis], 0);
      for (const [index, span] of spans.entries()) {
        // Playwright boundingBox includes SVG stroke. Compare the actual geometry
        // transformed into screen pixels, excluding the decorative 2px stroke.
        const box = await evidence
          .locator('rect')
          .nth(index)
          .evaluate((element: SVGRectElement) => {
            const bounds = element.getBBox();
            const matrix = element.getScreenCTM()!;
            const start = new DOMPoint(bounds.x, bounds.y).matrixTransform(matrix);
            const end = new DOMPoint(
              bounds.x + bounds.width,
              bounds.y + bounds.height,
            ).matrixTransform(matrix);
            return { x: start.x, y: start.y, width: end.x - start.x, height: end.y - start.y };
          });
        const scaleX = imageBox!.width / detail.image_width;
        const scaleY = imageBox!.height / detail.image_height;
        expect(box!.x - imageBox!.x).toBeCloseTo(span.box[0] * scaleX, 0);
        expect(box!.y - imageBox!.y).toBeCloseTo(span.box[1] * scaleY, 0);
        expect(box!.width).toBeCloseTo((span.box[2] - span.box[0]) * scaleX, 0);
        expect(box!.height).toBeCloseTo((span.box[3] - span.box[1]) * scaleY, 0);
      }
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(
        true,
      );
      if (zoom === 1) {
        const path = testInfo.outputPath(`source-${width}.png`);
        await source.screenshot({ path });
        await testInfo.attach(`source-${width}`, { path, contentType: 'image/png' });
      }
    }
  }
  await zoomSelect.selectOption('1');
  await page.setViewportSize({ width: 1280, height: 850 });
}
