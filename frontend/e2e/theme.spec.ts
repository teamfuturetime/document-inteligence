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
