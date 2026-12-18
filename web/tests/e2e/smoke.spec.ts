import { expect, test, type Page } from '@playwright/test';

const SHOTS = 'test-results/screenshots';

function walkAroundNotice(page: Page) {
  return page.locator('[data-capability="walk-around-ar"]');
}

test.beforeEach(async ({ page }) => {
  page.on('console', (message) => console.log(`[browser ${message.type()}] ${message.text()}`));
  page.on('pageerror', (error) => console.log(`[browser pageerror] ${error.message}`));
});

test('the start page loads and says walk-around AR is missing', async ({ page }) => {
  await page.goto('./');

  await expect(page.getByRole('heading', { name: 'Outdoor AR' })).toBeVisible();
  const notice = walkAroundNotice(page);
  await expect(notice).toBeVisible();
  await expect(notice).toContainText("Walk-around AR isn't available on this device or browser.");
  await expect(notice).toContainText("You're in the simpler 'look around' mode");
  await expect(page.locator('#start-mode')).toContainText("'look around' mode");
  await page.screenshot({ path: `${SHOTS}/01-start-with-walk-around-notice.png` });
});

test('clicking the notice opens the info page at the walk-around section', async ({ page, context }) => {
  await page.goto('./');
  const notice = walkAroundNotice(page);
  await expect(notice).toBeVisible();

  const [info] = await Promise.all([context.waitForEvent('page'), notice.locator('a.notice-link').click()]);
  await info.waitForLoadState('load');

  const url = new URL(info.url());
  expect(url.pathname).toMatch(/\/capabilities\.html$/);
  expect(url.hash).toBe('#walk-around-ar');
  const section = info.locator('section#walk-around-ar');
  await expect(section).toBeVisible();
  await expect(section).toHaveClass(/is-target/);
  await expect(section).toBeInViewport();
  await expect(section.getByRole('heading', { name: 'Walk-around AR' })).toBeVisible();
  await expect(section).toContainText('What you can do');
  await expect(info.locator('section.capability')).toHaveCount(7);
  await info.screenshot({ path: `${SHOTS}/02-info-page-walk-around.png` });
  await info.screenshot({ path: `${SHOTS}/03-info-page-full.png`, fullPage: true });
});

test('the X closes the notice straight away', async ({ page }) => {
  await page.goto('./');
  const notice = walkAroundNotice(page);
  await expect(notice).toBeVisible();

  await notice.getByRole('button', { name: /^Close/ }).click();

  await expect(notice).toHaveCount(0, { timeout: 1_000 });
});

test('the notice goes away by itself after about five seconds', async ({ page }) => {
  await page.goto('./');
  const notice = walkAroundNotice(page);
  await expect(notice).toBeVisible();
  const shownAt = Date.now();

  await page.waitForTimeout(3_500);
  await expect(notice).toBeVisible();

  await expect(notice).toHaveCount(0, { timeout: 4_000 });
  const visibleForMs = Date.now() - shownAt;
  console.log(`walk-around notice visibleForMs=${visibleForMs}`);
  expect(visibleForMs).toBeGreaterThanOrEqual(4_500);
  expect(visibleForMs).toBeLessThanOrEqual(7_500);
});

test('start, create a scene and place an object over the fake camera', async ({ page }) => {
  await page.goto('./');
  await page.getByRole('button', { name: 'Start' }).click();

  await expect(page.locator('#ar')).toBeVisible();
  await expect(page.locator('#scene-name')).toHaveText('No scene open');
  await expect(page.locator('[data-capability="motion-sensors"]')).toBeVisible({ timeout: 6_000 });

  await page.getByRole('button', { name: 'New scene' }).click();
  await page.getByPlaceholder('New scene name').fill('Smoke test');
  await page.getByRole('button', { name: 'Create' }).click();
  await expect(page.locator('#scene-name')).toHaveText('Smoke test');
  await expect(page.locator('#scene-status')).toContainText('Spot not saved: tracking had not started');

  await expect(page.locator('.notice')).toHaveCount(0, { timeout: 15_000 });
  await page.getByRole('button', { name: '+ Object' }).click();
  await page.getByRole('button', { name: 'Meter Cube' }).click();
  const canvas = page.locator('#scene');
  const box = await canvas.boundingBox();
  if (!box) throw new Error('No canvas box');
  await page.mouse.click(box.x + box.width / 2, box.y + box.height * 0.75);

  await expect(page.locator('#selected-name')).toHaveText('Meter Cube');
  const stored = await page.evaluate(() => {
    const keys = Object.keys(window.localStorage).filter((key) => key.startsWith('outdoor-ar.scene.'));
    return keys.map((key) => window.localStorage.getItem(key) ?? '');
  });
  expect(stored).toHaveLength(1);
  expect(stored[0]).toContain('"assetId": "METER_CUBE"');
  await page.screenshot({ path: `${SHOTS}/04-scene-with-cube.png` });
});
