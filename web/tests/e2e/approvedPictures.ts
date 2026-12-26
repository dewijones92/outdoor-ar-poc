import { expect, type Page } from '@playwright/test';

export async function expectLikeApproved(page: Page, name: string): Promise<void> {
  await expect(page).toHaveScreenshot(`${name}.png`, { timeout: 20_000 });
}
