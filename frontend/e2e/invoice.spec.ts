import { recordExportEvidence } from './export-evidence';
import { openLibrary, openWorkspace } from './navigation';
import { expect, test } from '@playwright/test';
import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { checkSourceGeometry } from './source-geometry';
import { checkXlsxDownload } from './xlsx-download';
import { checkDocxDownload } from './docx-download';
import { checkPngDownload } from './png-download';
import { checkPptxDownload } from './pptx-download';

for (const kind of ['png', 'jpeg', 'pdf'] as const) {
  test(`native invoice ${kind}: upload, persisted edit, conflict, confirm and JSON download`, async ({
    page,
  }, testInfo) => {
    const ready = await page.request.get('/api/v1/capabilities');
    const capabilities = await ready.json();
    expect(capabilities.ocr_ready).toBe(true);
    expect(capabilities.upload_media_types).toContain('application/pdf');
    const filename = `hoa_don_007.${kind}`;
    const inputPath =
      kind === 'pdf' ? '../../pipeline/tests/fixtures/pdf/' : '../../data/product/images/';
    await page.goto('/');
    await openWorkspace(page);
    if (kind === 'jpeg') {
      // Transport-format regression derived from the permitted development PNG;
      // this is neither a new evaluation dataset nor an accuracy measurement.
      const png = await readFile(
        new URL('../../data/product/images/hoa_don_007.png', import.meta.url),
      );
      const jpeg = await page.evaluate(async (bytes) => {
        const image = await createImageBitmap(
          new Blob([new Uint8Array(bytes)], { type: 'image/png' }),
        );
        const canvas = document.createElement('canvas');
        canvas.width = image.width;
        canvas.height = image.height;
        canvas.getContext('2d')!.drawImage(image, 0, 0);
        image.close();
        return canvas.toDataURL('image/jpeg', 0.95).split(',')[1];
      }, Array.from(png));
      await page.getByLabel('PNG/JPG/PDF một trang').setInputFiles({
        name: filename,
        mimeType: 'image/jpeg',
        buffer: Buffer.from(jpeg, 'base64'),
      });
    } else {
      await page
        .getByLabel('PNG/JPG/PDF một trang')
        .setInputFiles(fileURLToPath(new URL(inputPath + filename, import.meta.url)));
    }
    await page.getByRole('button', { name: 'Xử lý', exact: true }).click();
    const review = page.getByRole('region', { name: 'Kiểm tra và sửa kết quả' });
    const seller = page.locator('#field-seller_name');
    await expect(seller).toBeEnabled({ timeout: 40_000 });
    const source = await page.request.get('/api/v1/documents');
    const doc = (await source.json()).items.find(
      (item: { filename: string }) => item.filename === filename,
    );
    expect(doc).toBeDefined();
    let detail = await (await page.request.get(`/api/v1/documents/${doc.document_id}`)).json();
    expect(detail.run.status).toBe('succeeded');
    expect(detail.run.metadata.prediction_source).toBe('model');
    expect(detail.run.spans.length).toBeGreaterThan(0);
    const originalPrediction = detail.run.fields;
    if (kind === 'pdf') {
      expect(detail.run.metadata.preprocessing.source_frame).toBe('pdf_raster_pixels_top_left');
    }
    await checkSourceGeometry(page, detail, 'invoice_number', testInfo);

    if (kind === 'png') {
      const panel = page.getByRole('region', { name: 'Đối chiếu ảnh nguồn' });
      for (const zoom of ['1', '1.5', '2']) {
        await seller.focus();
        await panel.getByRole('combobox', { name: 'Thu phóng' }).selectOption(zoom);
        await panel.getByRole('button', { name: 'Chọn trường Số hóa đơn' }).first().click();
        await expect(panel.getByRole('img', { name: 'Bằng chứng OCR: Số hóa đơn' })).toBeVisible({
          timeout: 3000,
        });
      }
      for (const key of ['Enter', 'Space']) {
        await seller.focus();
        const evidence = panel.getByRole('button', { name: 'Chọn trường Số hóa đơn' }).first();
        await evidence.focus();
        await page.keyboard.press(key);
        await expect(page.locator('#field-invoice_number')).toBeFocused();
      }
    }

    // Required null survives save/reload; confirmation stays blocked.
    await seller.fill('');
    await review.getByRole('button', { name: 'Lưu nháp', exact: true }).click();
    await expect(
      review.getByRole('button', { name: 'Xác nhận bản lưu', exact: true }),
    ).toBeDisabled();
    await expect(review.getByText('Đã lưu nháp trên máy chủ.', { exact: true })).toBeVisible();
    detail = await (await page.request.get(`/api/v1/documents/${doc.document_id}`)).json();
    expect(detail.review.effective_data.seller_name).toBeNull();
    const staleRevision = detail.review.revision;
    await page.reload();
    await openWorkspace(page);
    await openLibrary(page);
    await page
      .getByRole('row')
      .filter({ hasText: filename })
      .getByRole('button', { name: 'Mở tài liệu', exact: true })
      .click();
    await expect(seller).toHaveValue('');

    // Visible development-sample values are a scripted review, not a prediction metric.
    const visible = {
      invoice_number: '0041007',
      invoice_date: '2026-10-08',
      seller_name: 'Công ty Giả Lập 107',
      total_amount: '1000000',
      currency: 'VND',
    };
    for (const [field, value] of Object.entries(visible)) {
      await page.locator(`#field-${field}`).fill(value);
    }
    await review.getByRole('button', { name: 'Lưu nháp', exact: true }).click();
    await expect(review.getByText('Đã lưu nháp trên máy chủ.', { exact: true })).toBeVisible();
    const stale = await page.request.put(`/api/v1/documents/${doc.document_id}/review`, {
      data: {
        run_id: detail.run.run_id,
        expected_revision: staleRevision,
        fields: { seller_name: { is_reviewed: true, reviewed_value: 'Stale write' } },
      },
    });
    expect(stale.status()).toBe(409);
    await review.getByRole('button', { name: 'Xác nhận bản lưu', exact: true }).click();
    const exportButton = review.getByRole('button', { name: 'Xuất JSON đã xác nhận', exact: true });
    await expect(exportButton).toBeEnabled();
    const jsonResponse = page.waitForResponse((r) => new URL(r.url()).pathname.endsWith('/export'));
    const downloaded = page.waitForEvent('download');
    await exportButton.click();
    const download = await downloaded;
    const path = await download.path();
    expect(path).not.toBeNull();
    const exported = JSON.parse(await readFile(path!, 'utf8'));
    expect(exported.document_type).toBe('hoa_don');
    expect(exported.data).toEqual({ ...visible, total_amount: 1000000 });
    detail = await (await page.request.get(`/api/v1/documents/${doc.document_id}`)).json();
    expect(exported.document_id).toBe(doc.document_id);
    expect(exported.run_id).toBe(detail.run.run_id);
    expect(exported.review_status).toBe('confirmed');
    expect(exported.revision).toBe(detail.review.revision);
    expect(detail.review.review_status).toBe('confirmed');
    expect(detail.run.fields).toEqual(originalPrediction);
    await recordExportEvidence(page, testInfo, exported, 'json', await jsonResponse, download);
    await checkXlsxDownload(page, testInfo, exported);
    await checkDocxDownload(page, testInfo, exported);
    await checkPngDownload(page, testInfo, exported);
    await checkPptxDownload(page, testInfo, exported);
    await review.screenshot({ path: testInfo.outputPath(`invoice-${kind}-review.png`) });
    await page.screenshot({
      path: testInfo.outputPath(`invoice-${kind}-confirmed.png`),
      fullPage: true,
    });
  });
}
