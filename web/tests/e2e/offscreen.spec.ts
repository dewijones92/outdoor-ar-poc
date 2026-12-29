import { expect, test } from '@playwright/test';
import {
  createScene,
  holdPhoneUpright,
  logBrowser,
  placeCube,
  shot,
  startAr,
  turnPhoneTo,
  waitForNoticesToGo,
} from './phone';

const HERE = { latitude: 52.34567, longitude: -4.76543, accuracy: 4 };

test.use({ viewport: { width: 412, height: 915 }, geolocation: HERE });

test.beforeEach(({ page }) => logBrowser(page));

test('edge arrows appear when turning away from a placed object and hide when looking back', async ({ page }) => {
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await waitForNoticesToGo(page);
  await createScene(page, 'Finder');
  await placeCube(page);

  const visiblePills = page.locator('.offscreen-pill:not([hidden])');
  await expect(visiblePills).toHaveCount(0);

  await turnPhoneTo(page, 270);
  await expect(visiblePills).toHaveCount(1);
  await expect(visiblePills).toContainText('Meter Cube');
  await expect(visiblePills).toHaveAttribute('data-edge-x', '0.000');
  await shot(page, '78-offscreen-arrow-left');

  await turnPhoneTo(page, 90);
  await expect(visiblePills).toHaveCount(1);
  await expect(visiblePills).toHaveAttribute('data-edge-x', '1.000');
  await expect(visiblePills).toHaveClass(/is-right/);

  await turnPhoneTo(page, 180);
  await expect(visiblePills).toHaveCount(1);
  const behindEdgeX = await visiblePills.getAttribute('data-edge-x');
  const behindEdgeY = Number(await visiblePills.getAttribute('data-edge-y'));
  expect(behindEdgeX).toMatch(/^(0\.000|1\.000)$/);
  expect(behindEdgeY).toBeLessThan(0.85);

  await turnPhoneTo(page, 0, 155);
  await expect(visiblePills).toHaveCount(1);
  await expect(visiblePills).toHaveAttribute('data-edge-y', '1.000');
  const bottomPillBox = await visiblePills.boundingBox();
  const toolbarBox = await page.locator('#toolbar-stack').boundingBox();
  expect(bottomPillBox).not.toBeNull();
  expect(toolbarBox).not.toBeNull();
  if (bottomPillBox && toolbarBox) expect(bottomPillBox.y + bottomPillBox.height).toBeLessThanOrEqual(toolbarBox.y);

  await turnPhoneTo(page, 0, 20);
  await expect(visiblePills).toHaveCount(1);
  await expect(visiblePills).toHaveAttribute('data-edge-y', '0.000');
  const topPillBox = await visiblePills.boundingBox();
  const hudBox = await page.locator('.hud').boundingBox();
  expect(topPillBox).not.toBeNull();
  expect(hudBox).not.toBeNull();
  if (topPillBox && hudBox) expect(topPillBox.y).toBeGreaterThanOrEqual(hudBox.y + hudBox.height);

  await turnPhoneTo(page, 0);
  await expect(visiblePills).toHaveCount(0);

  await turnPhoneTo(page, 270);
  await expect(visiblePills).toHaveCount(1);
  await page.locator('[data-action="close-scene"]').click();
  await expect(visiblePills).toHaveCount(0);
});
