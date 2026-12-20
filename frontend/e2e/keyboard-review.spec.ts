import readiness from '../../contracts/examples/readiness-ready.json' with { type: 'json' };
import { expect, test, type Locator, type Page } from '@playwright/test';
import type { DocumentDetail } from '../src/features/documents/api';

async function tabTo(page: Page, target: Locator) {
  for (let i = 0; i < 90; i++) {
    if (await target.evaluate((element) => element === document.activeElement)) return;
    const backwards = await target.evaluate(
      (element) =>
        !!(
          element.compareDocumentPosition(document.activeElement!) &
          Node.DOCUMENT_POSITION_FOLLOWING
        ),
    );
    await page.keyboard.press(backwards ? 'Shift+Tab' : 'Tab');
  }
  throw new Error('Target was not reachable by Tab');
}

for (const { width, moveFocus } of [1280, 390].flatMap((width) =>
  [false, true].map((moveFocus) => ({ width, moveFocus })),
)) {
  test(`keyboard review, null, recovery, conflict and confirmed export at ${width}px, moved focus ${moveFocus} (HTTP doubles)`, async ({
    page,
  }, testInfo) => {
    await page.setViewportSize({ width, height: 850 });
    const colorScheme = width === 390 ? 'dark' : 'light';
    await page.emulateMedia({ colorScheme });
    let current: DocumentDetail = {
      document_id: 'keyboard',
      document_type: 'hoa_don',
      filename: 'synthetic-keyboard.png',
      data_origin: 'synthetic',
      input_sha256: 'a'.repeat(64),
      image_width: 100,
      image_height: 100,
      created_at: '2026-11-20T00:00:00Z',
      latest_run_id: 'run',
      status: 'succeeded',
      image_url: '/keyboard-image',
      is_latest_run: true,
      definitions: [
        { field_id: 'seller_name', label: 'Đơn vị bán hàng', value_type: 'text', required: true },
      ],
      run: {
        run_id: 'run',
        status: 'succeeded',
        created_at: '2026-11-20T00:00:00Z',
        fields: [],
        spans: [],
      },
      review: {
        revision: 1,
        review_status: 'draft',
        saved_at: '2026-11-20T00:00:00Z',
        fields: { seller_name: { is_reviewed: false, reviewed_value: null } },
        effective_data: { seller_name: 'Synthetic seller' },
        validation_issues: [],
      },
    };
    let failure = 0;
    let holdSave = false;
    let finishSave: (() => void) | undefined;
    let finishConfirm: (() => void) | undefined;
    let nullSaved = false;
    let writes = 0;
    let exportRequests = 0;
    let xlsxRequests = 0;
    let docxRequests = 0;
    let finishDocx: (() => void) | undefined;
    let finishXlsx: (() => void) | undefined;
    await page.route('**/keyboard-image?*', (route) =>
      route.fulfill({
        contentType: 'image/svg+xml',
        body: '<svg xmlns="http://www.w3.org/2000/svg" width="100" height="100"/>',
      }),
    );
    await page.route('**/api/v1/**', async (route) => {
      const path = new URL(route.request().url()).pathname;
      let value: unknown = current;
      if (path.endsWith('/readiness')) value = readiness;
      else if (path.endsWith('/auth/session'))
        value = { mode: 'local', user: null, csrf_token: null };
      else if (path.endsWith('/capabilities'))
        value = {
          features: {},
          max_upload_bytes: 5242880,
          model_benchmark_status: 'not_measured',
          ocr_ready: true,
          provider_mode: 'tesseract',
          supported_schemas: [],
        };
      else if (path.endsWith('/document-schemas')) value = [];
      else if (path.endsWith('/insights')) value = { documents: 1 };
      else if (path.endsWith('/history')) value = { runs: [], events: [] };
      else if (path.endsWith('/documents'))
        value = { items: [current], total: 1, offset: 0, limit: 10 };
      else if (path.endsWith('/review')) {
        writes++;
        const body = route.request().postDataJSON();
        expect(body.run_id).toBe('run');
        expect(body.expected_revision).toBe(current.review!.revision);
        expect(body.expected_status).toBe('draft');
        if (failure) {
          const status = failure;
          failure = 0;
          return route.fulfill({
            status,
            json: {
              error: {
                code: status === 409 ? 'REVISION_CONFLICT' : 'SAVE_FAILED',
                message: 'Giữ chỉnh sửa để đối chiếu.',
              },
            },
          });
        }
        if (holdSave) {
          holdSave = false;
          await new Promise<void>((resolve) => (finishSave = resolve));
        }
        const field = body.fields.seller_name;
        nullSaved ||= field.is_reviewed && field.reviewed_value === null;
        current = {
          ...current,
          review: {
            ...current.review!,
            revision: current.review!.revision + 1,
            fields: body.fields,
            effective_data: { seller_name: field.reviewed_value },
            validation_issues:
              field.reviewed_value === null
                ? [
                    {
                      field_path: 'seller_name',
                      code: 'REQUIRED',
                      message: 'Cần đơn vị bán hàng',
                      severity: 'error',
                    },
                  ]
                : [],
          },
        };
        value = current;
      } else if (path.endsWith('/confirm')) {
        expect(route.request().postDataJSON()).toEqual({
          run_id: 'run',
          expected_revision: current.review!.revision,
        });
        expect(current.review!.validation_issues).toHaveLength(0);
        current = { ...current, review: { ...current.review!, review_status: 'confirmed' } };
        await new Promise<void>((resolve) => (finishConfirm = resolve));
        value = current;
      } else if (path.endsWith('/export/docx')) {
        docxRequests++;
        const query = new URL(route.request().url()).searchParams;
        expect(query.get('run_id')).toBe('run');
        expect(query.get('revision')).toBe(String(current.review!.revision));
        if (docxRequests === 1)
          return route.fulfill({
            status: 500,
            json: {
              error: {
                code: 'INTERNAL_ERROR',
                message: 'Synthetic Word failure',
                request_id: 'keyboard-docx-1',
              },
            },
          });
        await new Promise<void>((resolve) => (finishDocx = resolve));
        return route.fulfill({
          contentType: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
          body: Buffer.from([0x50, 0x4b, 135, 0, 255]),
          headers: { 'Content-Disposition': 'attachment; filename="wrong.json"' },
        });
      } else if (path.endsWith('/export/xlsx')) {
        xlsxRequests++;
        const query = new URL(route.request().url()).searchParams;
        expect(query.get('run_id')).toBe('run');
        expect(query.get('revision')).toBe(String(current.review!.revision));
        if (xlsxRequests <= 2)
          return route.fulfill({
            status: xlsxRequests === 1 ? 422 : 500,
            json: {
              error: {
                code: xlsxRequests === 1 ? 'EXPORT_TOO_LARGE' : 'INTERNAL_ERROR',
                message: 'Synthetic Excel failure',
                request_id: `keyboard-xlsx-${xlsxRequests}`,
              },
            },
          });
        await new Promise<void>((resolve) => (finishXlsx = resolve));
        return route.fulfill({
          contentType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
          body: Buffer.from([0x50, 0x4b, 0, 255, 17]),
          headers: { 'Content-Disposition': 'attachment; filename="wrong.json"' },
        });
      } else if (path.endsWith('/export')) {
        exportRequests++;
        if (exportRequests === 1)
          return route.fulfill({
            status: 500,
            json: {
              error: {
                code: 'EXPORT_FAILED',
                message: 'Không tạo được tệp. Hãy thử xuất lại.',
                request_id: 'keyboard-export-131',
              },
            },
          });
        const query = new URL(route.request().url()).searchParams;
        expect(query.get('run_id')).toBe('run');
        expect(query.get('revision')).toBe(String(current.review!.revision));
        expect(current.review!.review_status).toBe('confirmed');
        value = {
          run_id: 'run',
          revision: current.review!.revision,
          data: current.review!.effective_data,
        };
        return route.fulfill({
          json: value,
          headers: {
            'Content-Disposition': 'attachment; filename="../../wrong-revision.docx"',
          },
        });
      }
      await route.fulfill({ json: value });
    });
    const button = (name: string) => page.getByRole('button', { name, exact: true });
    const input = page.getByRole('textbox', { name: 'Đơn vị bán hàng *' });
    async function activate(name: string, key = 'Enter') {
      await tabTo(page, button(name));
      await page.keyboard.press(key);
    }
    async function open() {
      await expect(page.getByRole('heading', { name: 'Xử lý tài liệu' })).toBeVisible();
      await activate('Tài liệu của tôi');
      await activate('Mở tài liệu');
    }
    await page.goto('/');
    await open();
    await expect(page.getByRole('heading', { name: 'Kiểm tra dữ liệu' })).toBeFocused();
    await tabTo(page, input);
    await page.keyboard.press('ControlOrMeta+A');
    await page.keyboard.press('Backspace');
    await expect(page.getByRole('status', { name: 'Trạng thái lưu' })).toContainText('Đã lưu nháp');
    expect(nullSaved).toBe(true);
    await expect(page.getByRole('status', { name: 'Kiểm tra tính hợp lệ' })).toContainText(
      '1 trường',
    );
    await expect(button('Xác nhận bản lưu')).toBeDisabled();
    failure = 409;
    await page.keyboard.insertText('Local edits');
    await expect(page.getByRole('alert', { name: 'Lỗi lưu bản rà soát' })).toContainText(
      'REVISION_CONFLICT',
    );
    await expect(input).toBeFocused();
    const beforeCompare = writes;
    await activate('Đối chiếu bản mới');
    await expect(
      page.getByRole('region', { name: 'Đối chiếu chỉnh sửa với máy chủ' }),
    ).toBeFocused();
    expect(writes).toBe(beforeCompare);
    await activate('Giữ chỉnh sửa, dùng revision mới', 'Space');
    await expect(input).toBeFocused();
    await expect(input).toHaveValue('Local edits');
    // Resume after comparison is an explicit write under reconnect guards.
    await activate('Lưu nháp');
    await expect(input).toBeFocused();
    await expect(page.getByRole('status', { name: 'Trạng thái lưu' })).toContainText('Đã lưu nháp');
    failure = 500;
    await page.keyboard.press('ControlOrMeta+A');
    await page.keyboard.insertText('Recovered pending');
    await expect(page.getByRole('alert')).toContainText('SAVE_FAILED');
    await activate('Lưu nháp', 'Space');
    await expect(input).toBeFocused();
    await expect(page.getByRole('status', { name: 'Trạng thái lưu' })).toContainText('Đã lưu nháp');
    failure = 500;
    await page.keyboard.insertText(' pending');
    await expect(page.getByRole('alert')).toContainText('SAVE_FAILED');
    holdSave = true;
    await activate('Lưu nháp');
    await expect.poll(() => !!finishSave).toBe(true);
    const source = button('Xem vùng nguồn: Đơn vị bán hàng');
    await tabTo(page, source);
    finishSave!();
    await expect(page.getByRole('status', { name: 'Trạng thái lưu' })).toContainText('Đã lưu nháp');
    await expect(source).toBeFocused();
    await tabTo(page, input);
    failure = 500;
    await page.keyboard.press('ControlOrMeta+A');
    await page.keyboard.insertText('Unsaved after focus move');
    await expect(page.getByRole('alert')).toContainText('SAVE_FAILED');
    await page.reload();
    await open();
    await expect(page.getByRole('alert', { name: 'Lỗi lưu bản rà soát' })).toBeFocused();
    await expect(input).toHaveValue('Unsaved after focus move');
    await activate('Đối chiếu bản mới');
    await activate('Bỏ chỉnh sửa, tải bản máy chủ', 'Space');
    await expect(input).toBeFocused();
    await expect(input).toHaveValue('Recovered pending pending');
    await activate('Xác nhận bản lưu');
    await expect.poll(() => !!finishConfirm).toBe(true);
    await expect(button('Xuất JSON đã xác nhận')).toBeDisabled();
    if (moveFocus) await tabTo(page, source);
    finishConfirm!();
    await expect(page.getByRole('status', { name: 'Trạng thái lưu' })).toContainText(
      'Đã xác nhận bản lưu',
    );
    await expect(button('Xuất JSON đã xác nhận')).toBeEnabled();
    await expect(moveFocus ? source : button('Xuất JSON đã xác nhận')).toBeFocused();
    const exportControls = page.getByRole('group', { name: 'Xuất tệp' });
    await expect(exportControls.getByRole('button', { name: 'Xuất JSON đã xác nhận' })).toHaveCSS(
      'background-color',
      colorScheme === 'dark' ? 'rgb(241, 245, 249)' : 'rgb(15, 23, 42)',
    );
    expect(await exportControls.evaluate((element) => element.scrollWidth)).toBeLessThanOrEqual(
      await exportControls.evaluate((element) => element.clientWidth),
    );
    const format = page.getByRole('combobox', { name: 'Định dạng xuất' });
    await tabTo(page, format);
    expect(await format.locator('option').allTextContents()).toEqual([
      'JSON',
      'Excel (XLSX)',
      'Word (DOCX)',
      'PNG',
      'PowerPoint (PPTX)',
    ]);
    await page.keyboard.press(process.platform === 'darwin' ? 'j' : 'Home');
    await expect(format).toHaveValue('json');
    await page.keyboard.press('Tab');
    await expect(button('Xuất JSON đã xác nhận')).toBeFocused();
    const downloads: string[] = [];
    page.on('download', (download) => downloads.push(download.suggestedFilename()));
    await page.keyboard.press('Space');
    const exportError = page.getByRole('alert', { name: 'Lỗi xuất tệp' });
    await expect(exportError).toBeFocused();
    await expect(exportError).toContainText('keyboard-export-131');
    expect(exportRequests).toBe(1);
    expect(downloads).toEqual([]);
    const downloadEvent = page.waitForEvent('download');
    await activate('Thử xuất lại JSON', 'Enter');
    const download = await downloadEvent;
    expect(download.suggestedFilename()).toBe(
      `document-keyboard-r${current.review!.revision}.json`,
    );
    const stream = await download.createReadStream();
    let json = '';
    for await (const chunk of stream!) json += chunk.toString();
    expect(JSON.parse(json).data.seller_name).toBe('Recovered pending pending');
    expect(exportRequests).toBe(2);
    expect(downloads).toEqual([download.suggestedFilename()]);
    await expect(button('Xuất JSON đã xác nhận')).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(button('Xuất JSON đã xác nhận')).not.toBeFocused();
    await expect(
      page.getByRole('img', { name: 'Bằng chứng OCR: Đơn vị bán hàng' }),
    ).toHaveAccessibleDescription(/chưa có bằng chứng/);

    // Excel payload is an explicit HTTP double; native workbook readback runs separately.
    await tabTo(page, format);
    // Headless Chromium on macOS opens the native picker on arrows. Use type-ahead there.
    if (process.platform === 'darwin') await page.keyboard.press('e');
    else {
      await page.keyboard.press('Home');
      await page.keyboard.press('ArrowDown');
    }
    await expect(format).toHaveValue('xlsx');
    await page.keyboard.press('Tab');
    const excel = button('Xuất Excel (XLSX) đã xác nhận');
    await expect(excel).toBeFocused();
    await expect(excel).toHaveCSS(
      'background-color',
      colorScheme === 'dark' ? 'rgb(241, 245, 249)' : 'rgb(15, 23, 42)',
    );
    expect(await exportControls.evaluate((element) => element.scrollWidth)).toBeLessThanOrEqual(
      await exportControls.evaluate((element) => element.clientWidth),
    );
    await page.keyboard.press('Space');
    await expect(exportError).toBeFocused();
    await expect(exportError).toContainText('EXPORT_TOO_LARGE');
    await expect(exportError).toContainText('keyboard-xlsx-1');
    await expect(exportError).toContainText('Chọn JSON trong Định dạng xuất');
    expect(xlsxRequests).toBe(1);
    expect(downloads).toHaveLength(1);
    await activate('Thử xuất lại Excel (XLSX)', 'Enter');
    await expect(exportError).toContainText('INTERNAL_ERROR');
    await expect(exportError).toContainText('keyboard-xlsx-2');
    await expect(exportError).not.toContainText('keyboard-xlsx-1');
    expect(xlsxRequests).toBe(2);
    expect(downloads).toHaveLength(1);
    const excelDownload = page.waitForEvent('download');
    await activate('Thử xuất lại Excel (XLSX)', 'Enter');
    await expect.poll(() => xlsxRequests).toBe(3);
    await expect(format).toBeDisabled();
    await expect(button('Đang tải tệp…')).toBeDisabled();
    if (moveFocus) await tabTo(page, source);
    finishXlsx!();
    const file = await excelDownload;
    expect(file.suggestedFilename()).toBe(`document-keyboard-r${current.review!.revision}.xlsx`);
    const bytes: Buffer[] = [];
    for await (const chunk of (await file.createReadStream())!) bytes.push(Buffer.from(chunk));
    expect(Buffer.concat(bytes)).toEqual(Buffer.from([0x50, 0x4b, 0, 255, 17]));
    await expect(moveFocus ? source : excel).toBeFocused();
    expect(exportRequests).toBe(2); // No automatic JSON fallback after either error.
    // Explicit HTTP double, independently covered by native DOCX package readback.
    await tabTo(page, format);
    if (process.platform === 'darwin') await page.keyboard.press('w');
    else {
      await page.keyboard.press('End');
      await page.keyboard.press('ArrowUp');
      await page.keyboard.press('ArrowUp');
    }
    await expect(format).toHaveValue('docx');
    await page.keyboard.press('Tab');
    const word = button('Xuất Word (DOCX) đã xác nhận');
    await expect(word).toBeFocused();
    await expect(word).toHaveCSS(
      'background-color',
      colorScheme === 'dark' ? 'rgb(241, 245, 249)' : 'rgb(15, 23, 42)',
    );
    expect(await exportControls.evaluate((e) => e.scrollWidth <= e.clientWidth)).toBe(true);
    await exportControls.screenshot({ path: testInfo.outputPath('word-controls.png') });
    await page.keyboard.press('Enter');
    await expect(exportError).toBeFocused();
    await expect(exportError).toContainText('keyboard-docx-1');
    await expect(exportError).not.toContainText('Excel');
    const wordDownload = page.waitForEvent('download');
    await activate('Thử xuất lại Word (DOCX)', 'Space');
    await expect.poll(() => docxRequests).toBe(2);
    await expect(format).toBeDisabled();
    if (moveFocus) await tabTo(page, source);
    finishDocx!();
    const docx = await wordDownload;
    expect(docx.suggestedFilename()).toBe(`document-keyboard-r${current.review!.revision}.docx`);
    const docxBytes: Buffer[] = [];
    for await (const chunk of (await docx.createReadStream())!) docxBytes.push(Buffer.from(chunk));
    expect(Buffer.concat(docxBytes)).toEqual(Buffer.from([0x50, 0x4b, 135, 0, 255]));
    await expect(moveFocus ? source : word).toBeFocused();
    expect(exportRequests).toBe(2);
    await tabTo(page, format);
    await page.keyboard.press(process.platform === 'darwin' ? 'j' : 'Home');
    await expect(format).toHaveValue('json');
    expect(exportRequests).toBe(2);
    await page.keyboard.press('Tab');
    const manualJson = page.waitForEvent('download');
    await page.keyboard.press('Enter');
    expect((await manualJson).suggestedFilename()).toBe(
      `document-keyboard-r${current.review!.revision}.json`,
    );
    expect(exportRequests).toBe(3);
  });
}
