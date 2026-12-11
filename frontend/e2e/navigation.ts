import { expect, type Page } from '@playwright/test';
/** Follow the real navigation UI, including the mobile modal drawer. */
export async function openWorkspace(page: Page) {
  await expect(page.getByRole('main')).toBeVisible();
  const trigger = page.getByRole('button', { name: 'Mở điều hướng', exact: true });
  if (await trigger.isVisible()) {
    await trigger.click();
    const drawer = page.getByRole('dialog', { name: 'Điều hướng di động' });
    await expect(drawer).toBeVisible();
    await drawer.getByRole('button', { name: 'Xử lý tài liệu', exact: true }).click();
    await expect(drawer).not.toBeVisible();
  } else {
    await page.getByRole('button', { name: 'Xử lý tài liệu', exact: true }).click();
  }
}
