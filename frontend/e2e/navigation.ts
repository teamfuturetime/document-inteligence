import { expect, type Page } from '@playwright/test';
export async function openIntroduction(page: Page) {
  await page
    .getByRole('banner')
    .getByRole('link', { name: /DocIntel/ })
    .click();
  await expect(page.locator('.intro-hero')).toBeVisible();
}

export async function openWorkspace(page: Page) {
  await expect(page.getByRole('main')).toBeVisible();
  if (await page.locator('.intro-hero').isVisible()) {
    await page.getByRole('button', { name: 'Bắt đầu xử lý tài liệu' }).click();
    await expect(page.locator('.intro-hero')).not.toBeVisible();
  }
}

export async function openLibrary(page: Page) {
  await page.getByRole('button', { name: 'Tài liệu của tôi', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Tài liệu của tôi', exact: true })).toBeVisible();
  await expect(page.locator('.upload-panel, .document-detail')).toHaveCount(0);
}
