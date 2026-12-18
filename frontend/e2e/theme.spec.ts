import { expect, test } from '@playwright/test';
import { fileURLToPath } from 'node:url';
import { openWorkspace } from './navigation';

test('theme layout and actual file-picker handshake across six widths (presentation)', async ({
  page,
}, testInfo) => {
  for (const width of [1440, 1024, 820, 768, 390, 320]) {
    await page.setViewportSize({ width, height: 900 });
    await page.goto('/');
    await expect(page.getByRole('heading', { name: 'OCR cho tài liệu tiếng Việt.' })).toBeVisible();
    await expect(page.getByRole('status', { name: 'Trạng thái backend' })).toContainText(
      'backend đã kết nối',
    );
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(
      true,
    );
    if (width >= 640) {
      const brand = page.locator('.app-sidebar .brand');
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
    await expect(
      page.getByRole('button', { name: 'Tải lên và nhận dạng', exact: true }),
    ).toBeDisabled();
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
  await expect(page.getByRole('heading', { name: 'OCR cho tài liệu tiếng Việt.' })).toBeVisible();
  await page.keyboard.press('Tab');
  await expect(page.getByRole('link', { name: 'Đi đến nội dung' })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.getByRole('main')).toBeFocused();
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
  await expect(page.getByRole('heading', { name: 'OCR cho tài liệu tiếng Việt.' })).toBeVisible();

  const headerThemeGroup = page
    .locator('.app-header')
    .getByRole('group', { name: 'Chế độ giao diện' });
  const lightBtn = headerThemeGroup.getByRole('button', { name: 'Giao diện sáng' });
  const darkBtn = headerThemeGroup.getByRole('button', { name: 'Giao diện tối' });
  const systemBtn = headerThemeGroup.getByRole('button', { name: 'Giao diện theo hệ thống' });

  await expect(systemBtn).toHaveAttribute('aria-pressed', 'true');
  expect(
    await page.evaluate(() => ({
      attr: document.documentElement.getAttribute('data-theme'),
      stored: window.localStorage.getItem('docintel.theme'),
    })),
  ).toEqual({ attr: null, stored: null });

  await lightBtn.click();
  await expect(lightBtn).toHaveAttribute('aria-pressed', 'true');
  await expect(darkBtn).toHaveAttribute('aria-pressed', 'false');
  expect(
    await page.evaluate(() => ({
      attr: document.documentElement.getAttribute('data-theme'),
      stored: window.localStorage.getItem('docintel.theme'),
      colorScheme: getComputedStyle(document.documentElement).colorScheme,
    })),
  ).toEqual({ attr: 'light', stored: 'light', colorScheme: 'light' });
  await page.screenshot({ path: testInfo.outputPath('light-intro-1440.png'), fullPage: true });

  await darkBtn.click();
  await expect(darkBtn).toHaveAttribute('aria-pressed', 'true');
  await expect(lightBtn).toHaveAttribute('aria-pressed', 'false');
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
  await expect(page.getByRole('heading', { name: 'OCR cho tài liệu tiếng Việt.' })).toBeVisible();
  await expect(darkBtn).toHaveAttribute('aria-pressed', 'true');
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

  await systemBtn.click();
  await expect(systemBtn).toHaveAttribute('aria-pressed', 'true');
  expect(
    await page.evaluate(() => ({
      hasAttr: document.documentElement.hasAttribute('data-theme'),
      stored: window.localStorage.getItem('docintel.theme'),
    })),
  ).toEqual({ hasAttr: false, stored: 'system' });

  await page.reload();
  await expect(systemBtn).toHaveAttribute('aria-pressed', 'true');
  expect(
    await page.evaluate(() => ({
      hasAttr: document.documentElement.hasAttribute('data-theme'),
      stored: window.localStorage.getItem('docintel.theme'),
    })),
  ).toEqual({ hasAttr: false, stored: 'system' });

  await darkBtn.click();
  await expect(darkBtn).toHaveAttribute('aria-pressed', 'true');

  for (const width of [1440, 1024, 820, 768, 390, 320]) {
    await page.setViewportSize({ width, height: 900 });
    await page.goto('/');
    await expect(page.getByRole('heading', { name: 'OCR cho tài liệu tiếng Việt.' })).toBeVisible();
    await expect(darkBtn).toHaveAttribute('aria-pressed', 'true');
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
      await expect(
        drawer.getByRole('group', { name: 'Chế độ giao diện' }).getByRole('button', {
          name: 'Giao diện tối',
        }),
      ).toHaveAttribute('aria-pressed', 'true');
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
  const dark = header.getByRole('button', { name: 'Giao diện tối' });
  const system = header.getByRole('button', { name: 'Giao diện theo hệ thống' });
  await system.click();
  await page.evaluate(() => {
    const save = Storage.prototype.setItem;
    Storage.prototype.setItem = function (key, value) {
      if (key === 'docintel.theme') throw new DOMException('Full', 'QuotaExceededError');
      save.call(this, key, value);
    };
  });
  await dark.click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
  await expect(dark).toHaveAttribute('aria-pressed', 'true');
  await expect(system).toHaveAttribute('aria-pressed', 'false');
  await page.setViewportSize({ width: 390, height: 850 });
  await page.getByRole('button', { name: 'Mở điều hướng', exact: true }).click();
  const drawer = page.getByRole('dialog', { name: 'Điều hướng di động' });
  await expect(drawer.getByRole('button', { name: 'Giao diện tối' })).toHaveAttribute(
    'aria-pressed',
    'true',
  );
  await drawer.getByRole('button', { name: 'Giao diện sáng' }).click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'light');
  await expect(dark).toHaveAttribute('aria-pressed', 'false');
  await page.reload();
  await expect(system).toHaveAttribute('aria-pressed', 'true');
  await expect(page.locator('html')).not.toHaveAttribute('data-theme', /.+/);
});
