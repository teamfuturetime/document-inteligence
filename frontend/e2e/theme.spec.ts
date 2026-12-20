import { readFile } from 'node:fs/promises';
import { expect, test } from '@playwright/test';
import { fileURLToPath } from 'node:url';
import { openIntroduction, openWorkspace } from './navigation';

test('theme layout and actual file-picker handshake across six widths (presentation)', async ({
  page,
}, testInfo) => {
  for (const width of [1440, 1024, 820, 768, 390, 320]) {
    await page.setViewportSize({ width, height: 900 });
    await page.goto('/');
    await openIntroduction(page);
    await expect(page.getByRole('heading', { name: 'OCR cho tài liệu tiếng Việt.' })).toBeVisible();
    await expect(page.getByRole('status', { name: 'Trạng thái backend' })).toContainText(
      'backend đã kết nối',
    );
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(
      true,
    );
    const signal = page.getByRole('banner').locator('.connection-indicator');
    await expect(signal).toHaveAttribute('data-status', 'ready');
    await expect(signal.locator('.connection-target')).toBeVisible();
    await expect(signal.locator('.connection-tip')).toBeHidden();
    await expect(page.locator('.connection-banner')).toHaveCount(0);
    if (width > 740) {
      const brand = page.locator('.top-navigation .brand');
      const mark = await brand.locator('.brand-mark').boundingBox();
      const text = await brand.locator('span').last().boundingBox();
      expect(mark).not.toBeNull();
      expect(text).not.toBeNull();
      expect(text!.x).toBeGreaterThanOrEqual(mark!.x + mark!.width + 8);
    }
    const heroTitle = await page
      .getByRole('heading', { name: 'OCR cho tài liệu tiếng Việt.' })
      .boundingBox();
    const statusTitle = await page
      .getByRole('heading', { name: 'Trạng thái hiện tại' })
      .boundingBox();
    expect(heroTitle).not.toBeNull();
    expect(statusTitle).not.toBeNull();
    expect(Math.abs(heroTitle!.x - statusTitle!.x)).toBeLessThanOrEqual(1);
    await page.screenshot({ path: testInfo.outputPath(`intro-${width}.png`), fullPage: true });
    await openWorkspace(page);
    await expect(page.getByRole('heading', { name: 'Thêm tài liệu' })).toBeVisible();
    const chosen = page.waitForEvent('filechooser');
    await page.locator('.file-picker').click();
    await (
      await chosen
    ).setFiles(
      fileURLToPath(new URL('../../data/product/images/hoa_don_007.png', import.meta.url)),
    );
    await expect(page.getByRole('group', { name: 'Tệp đã chọn' })).toContainText('hoa_don_007.png');
    await page.getByRole('button', { name: 'Bỏ tệp đã chọn' }).click();
    await expect(page.getByRole('group', { name: 'Tệp đã chọn' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: 'Xử lý', exact: true })).toBeDisabled();
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(
      true,
    );
    await page.screenshot({ path: testInfo.outputPath(`workspace-${width}.png`), fullPage: true });
  }
});

test('skip link modal Escape focus and reduced motion work in a real browser (presentation)', async ({
  page,
}) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.goto('/');
  await page.keyboard.press('Tab');
  await expect(page.getByRole('link', { name: 'Đi đến nội dung' })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.getByRole('main')).toBeFocused();
  await openIntroduction(page);
  expect(
    await page.locator('.intro-hero').evaluate((el) => getComputedStyle(el).animationName),
  ).toBe('none');
  const trigger = page.getByRole('button', { name: 'Mở điều hướng' });
  await trigger.focus();
  await page.keyboard.press('Enter');
  const drawer = page.getByRole('dialog', { name: 'Điều hướng di động' });
  await expect(drawer).toBeVisible();
  await expect(drawer.getByRole('button', { name: 'Đóng điều hướng' })).toBeFocused();
  await page.keyboard.press('Escape');
  await expect(drawer).not.toBeVisible();
  await expect(trigger).toBeFocused();
});

test('theme switching, reload persistence, and dark mode layout across six widths (presentation)', async ({
  page,
}, testInfo) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/');
  await openIntroduction(page);
  await expect(page.getByRole('heading', { name: 'OCR cho tài liệu tiếng Việt.' })).toBeVisible();

  const toggle = page.locator('.app-header').getByRole('button', { name: 'Chế độ tối' });
  await expect(toggle).toHaveCount(1);
  await expect(toggle).toHaveAttribute('aria-pressed', 'false');
  expect(
    await page.evaluate(() => ({
      attr: document.documentElement.getAttribute('data-theme'),
      stored: window.localStorage.getItem('docintel.theme'),
    })),
  ).toEqual({ attr: null, stored: null });

  await page.emulateMedia({ colorScheme: 'dark' });
  await expect(toggle).toHaveAttribute('aria-pressed', 'true');
  await toggle.click();
  await expect(toggle).toHaveAttribute('aria-pressed', 'false');
  expect(
    await page.evaluate(() => ({
      attr: document.documentElement.getAttribute('data-theme'),
      stored: window.localStorage.getItem('docintel.theme'),
      colorScheme: getComputedStyle(document.documentElement).colorScheme,
    })),
  ).toEqual({ attr: 'light', stored: 'light', colorScheme: 'light' });
  await page.screenshot({ path: testInfo.outputPath('light-intro-1440.png'), fullPage: true });

  await toggle.click();
  await expect(toggle).toHaveAttribute('aria-pressed', 'true');
  expect(
    await page.evaluate(() => ({
      attr: document.documentElement.getAttribute('data-theme'),
      stored: window.localStorage.getItem('docintel.theme'),
      colorScheme: getComputedStyle(document.documentElement).colorScheme,
      bg: getComputedStyle(document.body).backgroundColor,
    })),
  ).toEqual({
    attr: 'dark',
    stored: 'dark',
    colorScheme: 'dark',
    bg: 'rgb(9, 13, 22)',
  });

  await page.reload();
  await openIntroduction(page);
  await expect(page.getByRole('heading', { name: 'OCR cho tài liệu tiếng Việt.' })).toBeVisible();
  await expect(toggle).toHaveAttribute('aria-pressed', 'true');
  expect(
    await page.evaluate(() => ({
      attr: document.documentElement.getAttribute('data-theme'),
      stored: window.localStorage.getItem('docintel.theme'),
      colorScheme: getComputedStyle(document.documentElement).colorScheme,
    })),
  ).toEqual({ attr: 'dark', stored: 'dark', colorScheme: 'dark' });
  await page.screenshot({ path: testInfo.outputPath('dark-intro-1440.png'), fullPage: true });

  await openWorkspace(page);
  await expect(page.getByRole('heading', { name: 'Thêm tài liệu' })).toBeVisible();
  await page.screenshot({ path: testInfo.outputPath('dark-workspace-1440.png'), fullPage: true });

  await toggle.press('Space');
  await expect(toggle).toHaveAttribute('aria-pressed', 'false');
  await toggle.press('Enter');
  await expect(toggle).toHaveAttribute('aria-pressed', 'true');

  for (const width of [1440, 1024, 820, 768, 390, 320]) {
    await page.setViewportSize({ width, height: 900 });
    await page.goto('/');
    await openIntroduction(page);
    await expect(page.getByRole('heading', { name: 'OCR cho tài liệu tiếng Việt.' })).toBeVisible();
    await expect(toggle).toHaveAttribute('aria-pressed', 'true');
    expect(await page.evaluate(() => document.documentElement.getAttribute('data-theme'))).toBe(
      'dark',
    );
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(
      true,
    );

    if (width === 390) {
      const trigger = page.getByRole('button', { name: 'Mở điều hướng', exact: true });
      await trigger.click();
      const drawer = page.getByRole('dialog', { name: 'Điều hướng di động' });
      await expect(drawer).toBeVisible();
      await expect(drawer.getByRole('button', { name: 'Chế độ tối' })).toHaveAttribute(
        'aria-pressed',
        'true',
      );
      await drawer.getByRole('button', { name: 'Đóng điều hướng' }).click();
      await expect(drawer).not.toBeVisible();
    }

    await openWorkspace(page);
    await expect(page.getByRole('heading', { name: 'Thêm tài liệu' })).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(
      true,
    );
  }
});

test('theme controls share a session-only choice when storage is full', async ({ page }) => {
  await page.goto('/');
  const header = page.locator('.app-header');
  const toggle = header.getByRole('button', { name: 'Chế độ tối' });
  await page.evaluate(() => localStorage.setItem('docintel.theme', 'system'));
  await page.evaluate(() => {
    const save = Storage.prototype.setItem;
    Storage.prototype.setItem = function (key, value) {
      if (key === 'docintel.theme') throw new DOMException('Full', 'QuotaExceededError');
      save.call(this, key, value);
    };
  });
  await toggle.click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
  await expect(toggle).toHaveAttribute('aria-pressed', 'true');
  await page.setViewportSize({ width: 390, height: 850 });
  await page.getByRole('button', { name: 'Mở điều hướng', exact: true }).click();
  const drawer = page.getByRole('dialog', { name: 'Điều hướng di động' });
  const drawerToggle = drawer.getByRole('button', { name: 'Chế độ tối' });
  await expect(drawerToggle).toHaveAttribute('aria-pressed', 'true');
  await drawerToggle.click();
  await expect(drawerToggle).toHaveAttribute('aria-pressed', 'false');
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'light');
  await expect(toggle).toHaveAttribute('aria-pressed', 'false');
  await page.reload();
  await expect(toggle).toHaveAttribute('aria-pressed', 'false');
  await expect(page.locator('html')).not.toHaveAttribute('data-theme', /.+/);
});

test('Demo opens the bundled document without starting OCR or requesting the fixture API', async ({
  page,
}) => {
  const requests: string[] = [];
  page.on('request', (request) => {
    if (request.url().includes('/api/v1/fixtures') || request.method() === 'POST')
      requests.push(request.url());
  });
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Xử lý tài liệu' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Demo' })).toHaveCount(0);
  for (const width of [1280, 390]) {
    await page.setViewportSize({ width, height: 840 });
    await openIntroduction(page);
    const src = await page.locator('.hero-paper img').getAttribute('src');
    await page.getByRole('button', { name: 'Demo', exact: true }).click();
    const image = page.getByRole('img', { name: /Hóa đơn giả lập Mây Mart/ });
    await expect(image).toBeVisible();
    await expect
      .poll(() => image.evaluate((el) => (el as HTMLImageElement).naturalWidth))
      .toBeGreaterThan(0);
    await expect(image).toHaveAttribute('src', src!);
    await expect(page.getByRole('heading', { name: 'Hàng hóa · 8 dòng' })).toBeVisible();
    const field = page.getByRole('button', { name: /Táo đỏ/ });
    await field.click();
    await expect(field).toHaveAttribute('aria-pressed', 'true');
    await expect(page.getByRole('img', { name: 'Vùng đang chọn: Táo đỏ' })).toBeVisible();
    const pending = page.waitForEvent('download');
    await page.getByRole('link', { name: 'Xuất JSON' }).click();
    const file = await pending;
    expect(file.suggestedFilename()).toBe('demo-may-mart-000128.json');
    const sample = JSON.parse(await readFile(await file.path(), 'utf8'));
    expect(sample).toMatchObject({
      data_origin: 'synthetic',
      confirmed: false,
      data: {
        invoice_number: '000128',
        invoice_date: '2026-10-12',
        seller_name: 'Mây Mart',
        currency: 'VND',
        total_amount: 500000,
        tax_amount: null,
      },
    });
    expect(sample.data.items).toHaveLength(8);
    expect(sample.data.items[7]).toMatchObject({
      line_no: 8,
      product_name: 'Táo đỏ',
      quantity: '1',
      unit_price: 40000,
      line_amount: 40000,
    });
    expect(
      sample.data.items.reduce(
        (sum: number, item: { line_amount: number }) => sum + item.line_amount,
        0,
      ),
    ).toBe(500000);
    await page.getByRole('button', { name: 'Về giới thiệu' }).click();
    await openWorkspace(page);
  }
  expect(requests).toEqual([]);
});
