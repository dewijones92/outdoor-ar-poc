import { expect, test, type Page } from '@playwright/test';
import {
  createScene,
  holdPhoneUpright,
  logBrowser,
  loseAndRestoreGraphics,
  placeCube,
  placeObject,
  pretendItIs,
  saveSpot,
  shot,
  startAr,
  waitForNoticesToGo,
} from './phone';
import { cubeOnScreen, sceneRow, shadowsOnScreen } from './pictures';

const HERE = { latitude: 52.34567, longitude: -4.76543, accuracy: 4 };
const ONE_STEP_AWAY = { latitude: 52.34568, longitude: -4.76544, accuracy: 4 };
const MIDSUMMER_EVENING = '2025-06-21T18:15:00Z';
const MIDSUMMER_NOON = '2025-06-21T12:20:00Z';
const GROUND_BESIDE_THE_CUBE = 0.7;
const SHADE = 0.42 * 255;

test.use({ viewport: { width: 412, height: 915 }, geolocation: HERE });

test.beforeEach(({ page }) => logBrowser(page));

async function openAr(page: Page): Promise<void> {
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
}

async function besideTheCube(page: Page): Promise<{ left: number; right: number }> {
  const row = await sceneRow(page, GROUND_BESIDE_THE_CUBE);
  const usual = (from: number, to: number) => {
    const shades = row.slice(from, to).map(([, , , alpha]) => alpha);
    return shades.reduce((sum, shade) => sum + shade, 0) / shades.length;
  };
  return { left: usual(20, 60), right: usual(352, 392) };
}

test('an evening sun throws shadows to the east, and two together are no darker than one', async ({
  page,
  context,
}) => {
  await pretendItIs(page, MIDSUMMER_EVENING);
  await openAr(page);
  await createScene(page, 'Evening');
  await saveSpot(page, context, ONE_STEP_AWAY);
  await placeCube(page);
  await page.locator('[data-action="clear-selection"]').click();

  await expect.poll(async () => (await besideTheCube(page)).right).toBeGreaterThan(SHADE - 25);
  expect((await besideTheCube(page)).left, 'the side towards the sun').toBeLessThan(3);
  const alone = await shadowsOnScreen(page);
  expect(alone.darkest).toBeGreaterThan(SHADE - 10);
  await shot(page, '70-evening-shadow');

  await placeObject(page, 'Meter Cube', 0.25, 0.7);
  await page.locator('[data-action="clear-selection"]').click();
  await expect.poll(async () => (await sceneRow(page, 0.66))[70][3], 'the second cube is there').toBe(255);
  const together = await shadowsOnScreen(page);
  expect(together.darkest).toBeLessThanOrEqual(alone.darkest + 2);
  await shot(page, '71-two-shadows-together');

  await loseAndRestoreGraphics(page);
  await expect.poll(async () => (await besideTheCube(page)).right).toBeGreaterThan(SHADE - 25);
});

test('a midday sun leaves the ground on both sides of an object in the light', async ({ page, context }) => {
  await pretendItIs(page, MIDSUMMER_NOON);
  await openAr(page);
  await createScene(page, 'Midday');
  await saveSpot(page, context, ONE_STEP_AWAY);
  await placeCube(page);
  await page.locator('[data-action="clear-selection"]').click();

  await expect.poll(async () => (await shadowsOnScreen(page)).pixels, 'the ground is drawn').toBeGreaterThan(100);
  await shot(page, '79-midday-shadow');
  const cube = await cubeOnScreen(page);
  const { columnsWithoutSun } = await shadowsOnScreen(page);
  const unexplained = columnsWithoutSun.filter((column) => Math.abs(column - cube.middle) > cube.width / 2 + 5);
  expect(unexplained, 'columns of the screen with a shadow that nothing throws').toEqual([]);
});

test('a phone that cannot make a shadow map still gets soft spots under the objects', async ({ page }) => {
  await page.addInitScript(() => {
    const gl = WebGL2RenderingContext.prototype;
    gl.checkFramebufferStatus = () => WebGL2RenderingContext.FRAMEBUFFER_UNSUPPORTED;
  });
  await openAr(page);
  await createScene(page, 'Simple');
  await waitForNoticesToGo(page);
  await Promise.all([
    page.waitForEvent('console', (message) => message.text().includes('shadows technique=soft-spots')),
    placeCube(page),
  ]);
  await page.locator('[data-action="clear-selection"]').click();

  await expect.poll(async () => (await shadowsOnScreen(page)).pixels).toBeGreaterThan(300);
  expect((await shadowsOnScreen(page)).darkest).toBeLessThan(0.32 * 255);
  await shot(page, '72-soft-spot-shadow');
});
