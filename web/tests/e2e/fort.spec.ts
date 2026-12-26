import { expect, test, type Page } from '@playwright/test';
import { changeWorld, findTheGround, installFakeXr, startWalking } from './fakeXr';
import {
  createScene,
  holdPhoneUpright,
  logBrowser,
  paintedPixels,
  placeObject,
  shot,
  startAr,
  turnPhoneTo,
  waitForNoticesToGo,
} from './phone';
import { sceneRow } from './pictures';

const WIDTH = 412;
const MIDDLE = WIDTH / 2;
const FORT = 'Small Roman fort';
const JUST_ABOVE_THE_HORIZON = 0.485;

test.use({ viewport: { width: WIDTH, height: 915 } });

test.beforeEach(({ page }) => logBrowser(page));

async function wallsAhead(page: Page): Promise<{ middle: number; thinnest: number; sides: number }> {
  const row = (await sceneRow(page, JUST_ABOVE_THE_HORIZON)).map(([, , , alpha]) => alpha);
  const sides = [...row.slice(0, 20), ...row.slice(-20)];
  return { middle: row[Math.floor(row.length / 2)], thinnest: Math.min(...row), sides: Math.min(...sides) };
}

async function selectedAfterTap(page: Page, x: number, y: number): Promise<string> {
  await page.mouse.click(x, y);
  const name = page.locator('#selected-name');
  return (await name.isVisible()) ? ((await name.textContent()) ?? '') : '';
}

test('the fort stands with its gate before the person and can be walked into', async ({ page }) => {
  await installFakeXr(page);
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await createScene(page, 'Fort');
  await startWalking(page);
  await findTheGround(page);
  await placeObject(page, FORT);
  await page.locator('[data-action="clear-selection"]').click();

  await expect.poll(() => paintedPixels(page), { message: 'the gate fills much of the picture' }).toBeGreaterThan(60_000);
  await shot(page, '73-fort-before-the-gate');

  await changeWorld(page, { z: -18 });
  await expect
    .poll(async () => (await wallsAhead(page)).thinnest, { message: 'walls all along the horizon' })
    .toBeGreaterThan(200);
  await shot(page, '74-fort-inside');

  await changeWorld(page, { yaw: 180 });
  await expect.poll(async () => (await wallsAhead(page)).middle, { message: 'out through the gate' }).toBe(0);
  expect((await wallsAhead(page)).sides, 'the towers beside the gate').toBeGreaterThan(200);
  await shot(page, '75-fort-gate-from-inside');
});

test('inside the fort a tap reaches the ground and the things on it', async ({ page }) => {
  await installFakeXr(page);
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await createScene(page, 'Fort');
  await startWalking(page);
  await findTheGround(page);
  await placeObject(page, FORT);
  await page.locator('[data-action="clear-selection"]').click();
  await changeWorld(page, { z: -18 });

  await placeObject(page, 'Meter Cube', 0.25);
  await page.locator('[data-action="clear-selection"]').click();
  await expect.poll(() => selectedAfterTap(page, WIDTH * 0.25, 915 * 0.66)).toBe('Meter Cube');

  await changeWorld(page, { yaw: 45 });
  await expect.poll(() => selectedAfterTap(page, MIDDLE, 445), { message: 'a tent or the wall' }).toBe(FORT);
  await expect.poll(() => selectedAfterTap(page, MIDDLE, 640), { message: 'the ground of the yard' }).toBe('');
});

test('looking around, the fort stands before the person and not around them', async ({ page }) => {
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await createScene(page, 'Fort');
  await waitForNoticesToGo(page);
  await placeObject(page, FORT);
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(60_000);

  await turnPhoneTo(page, 180);
  await expect.poll(() => paintedPixels(page), { message: 'nothing of it is behind the person' }).toBe(0);
});
