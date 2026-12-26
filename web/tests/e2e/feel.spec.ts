import { expect, test } from '@playwright/test';
import {
  createScene,
  holdPhoneUpright,
  logBrowser,
  loseAndRestoreGraphics,
  paintedPixels,
  placeCube,
  shot,
  startAr,
  turnPhoneTo,
  waitForNoticesToGo,
} from './phone';

test.use({ viewport: { width: 412, height: 915 } });

test.beforeEach(({ page }) => {
  logBrowser(page);
  page.on('dialog', (dialog) => {
    throw new Error(`The browser's own pop-up appeared: ${dialog.message()}`);
  });
});

test('objects are drawn again after the phone takes the graphics away', async ({ page }) => {
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await createScene(page, 'Graphics');
  await placeCube(page);
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(500);

  await loseAndRestoreGraphics(page);

  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(500);
});

test('every object in the picker shows its own picture', async ({ page }) => {
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await createScene(page, 'Pictures');
  await waitForNoticesToGo(page);
  await page.locator('[data-action="show-assets"]').click();

  const pictures = page.locator('#asset-groups img:not([hidden])');
  await expect(pictures).toHaveCount(32, { timeout: 20_000 });
  const sources = await pictures.evaluateAll((images) => images.map((image) => (image as HTMLImageElement).src));
  expect(sources.every((source) => source.startsWith('data:image/png'))).toBe(true);
  expect(new Set(sources).size).toBe(32);
  await shot(page, '09-object-picker');
});

test('a Roman well and a fish stand on the ground in front of the person', async ({ page }) => {
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await createScene(page, 'Well and fish');
  await waitForNoticesToGo(page);

  let painted = 0;
  for (const [name, x, y] of [
    ['Roman Well', 0.62, 0.68],
    ['Fish', 0.25, 0.8],
  ] as const) {
    await page.locator('[data-action="show-assets"]').click();
    await page.locator('#assets-dialog').getByRole('button', { name }).click();
    await page.mouse.click(412 * x, 915 * y);
    await expect(page.locator('#selected-name')).toHaveText(name);
    await expect.poll(() => paintedPixels(page)).toBeGreaterThan(painted + 1_000);
    painted = await paintedPixels(page);
  }
  await page.locator('[data-action="clear-selection"]').click();
  await shot(page, '32-roman-well-and-fish');
});

test('renaming and deleting a scene happen in sheets inside the app', async ({ page }) => {
  await page.goto('./');
  await startAr(page);
  await createScene(page, 'Old name');
  await page.locator('[data-action="close-scene"]').click();
  await page.locator('[data-action="show-scenes"]').click();
  const list = page.locator('#scene-list');

  await list.getByRole('button', { name: 'Rename' }).click();
  await expect(page.locator('#rename-name')).toBeFocused();
  await expect(page.locator('#rename-name')).toHaveValue('Old name');
  await shot(page, '10-rename-sheet');
  await page.keyboard.press('Escape');
  await expect(page.locator('#rename-dialog')).toBeHidden();
  await expect(list).toContainText('Old name');

  await list.getByRole('button', { name: 'Rename' }).click();
  await page.locator('#rename-name').fill('New name');
  await page.locator('#rename-dialog button[value="yes"]').click();
  await expect(list).toContainText('New name');

  await list.getByRole('button', { name: 'Delete' }).click();
  await expect(page.locator('#delete-title')).toHaveText('Delete New name?');
  await shot(page, '11-delete-sheet');
  await page.mouse.click(200, 40);
  await expect(page.locator('#delete-dialog')).toBeHidden();
  await expect(list).toContainText('New name');

  await list.getByRole('button', { name: 'Delete' }).click();
  await page.locator('#delete-dialog button[value="yes"]').click();
  await expect(page.locator('#scene-list-empty')).toBeVisible();
});

test('two taps match the camera and the phone remembers it', async ({ page }) => {
  await page.setViewportSize({ width: 915, height: 412 });
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await createScene(page, 'Sideways');
  await waitForNoticesToGo(page);
  await shot(page, '12-landscape');

  await page.locator('[data-action="show-lens"]').click();
  await page.locator('[data-action="start-lens"]').click();
  await expect(page.locator('#lens-words')).toContainText('far away');
  await shot(page, '13-match-the-camera');
  const picture = await page.locator('#camera').evaluate((video) => {
    const { videoWidth, videoHeight } = video as HTMLVideoElement;
    return { width: videoWidth, height: videoHeight };
  });
  const cover = Math.max(915 / picture.width, 412 / picture.height);
  const longSide = Math.max(picture.width, picture.height) * cover;
  const radians = (degrees: number) => (degrees * Math.PI) / 180;
  const focal = longSide / (2 * Math.tan(radians(70 / 2)));
  await page.mouse.click(457.5, 206);
  await expect(page.locator('#lens-words')).toContainText('near the edge');
  await turnPhoneTo(page, 340);
  await page.mouse.click(457.5 - focal * Math.tan(radians(20)), 206);

  await expect(page.locator('#lens-words')).toContainText('Camera view matched');
  const stored = await page.evaluate(() => Number(window.localStorage.getItem('outdoor-ar.lens')));
  expect(stored).toBeGreaterThan(69);
  expect(stored).toBeLessThan(71);
});

test('the toolbar fits a phone 360 pixels wide', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 });
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await createScene(page, 'Narrow');
  await placeCube(page);

  for (const bar of ['#toolbar-open', '#toolbar-selected']) {
    const boxes = await page.locator(`${bar} button`).evaluateAll((buttons) =>
      buttons.map((control) => {
        const { left, right, top, width, height } = control.getBoundingClientRect();
        return { left, right, top, width, height };
      }),
    );
    expect(new Set(boxes.map((box) => Math.round(box.top))).size, `${bar} is one row`).toBe(1);
    for (const box of boxes) {
      expect(box.left).toBeGreaterThanOrEqual(0);
      expect(box.right).toBeLessThanOrEqual(360);
      expect(box.width).toBeGreaterThanOrEqual(43.5);
      expect(box.height).toBeGreaterThanOrEqual(43.5);
    }
  }
  await shot(page, '14-narrow-phone');
});
