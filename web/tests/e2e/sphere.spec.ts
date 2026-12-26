import { expect, test, type Page } from '@playwright/test';
import {
  createScene,
  downloadedBytes,
  holdPhoneUpright,
  logBrowser,
  loseAndRestoreGraphics,
  paintedPixels,
  placeCube,
  shot,
  startAr,
  turnPhoneTo,
  unzip,
  waitForNoticesToGo,
} from './phone';
import {
  FILE_NAME,
  FOUR_SIDES,
  FRONT,
  LEFT,
  RIGHT,
  choosePicture,
  difference,
  everywhere,
  expectMiddleOfScreen,
  openPictureSheet,
  sceneRow,
  screenPixel,
  setOpacity,
  showPicture,
  type Pixel,
} from './pictures';

const NOTHING: Pixel = [0, 0, 0, 0];
const GARDEN_FILE = '../app/src/main/assets/sample_garden_sphere.png';

test.use({ viewport: { width: 412, height: 915 } });

test.beforeEach(({ page }) => logBrowser(page));

async function openAr(page: Page): Promise<void> {
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await waitForNoticesToGo(page);
}

function said(page: Page, words: string): Promise<unknown> {
  return page.waitForEvent('console', (message) => message.text().includes(words));
}

async function pickFile(page: Page, path: string): Promise<void> {
  const [chooser] = await Promise.all([
    page.waitForEvent('filechooser'),
    page.locator('[data-action="choose-sphere-file"]').click(),
  ]);
  await chooser.setFiles(path);
}

test('one tap shows the Roman fort over the camera', async ({ page }) => {
  await openAr(page);

  await page.getByRole('button', { name: 'Roman fort' }).click();

  await expect(page.locator('#sphere-bar')).toBeVisible();
  await expect(page.locator('#sphere-dialog')).toBeHidden();
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(20_000);
  expect((await sceneRow(page, 0.12))[206][3], 'the beam over the gateway is drawn').toBeGreaterThan(200);
  expect((await sceneRow(page, 0.25))[206][3], 'the camera shows where the sky is').toBe(0);
  await shot(page, '31-roman-fort-over-the-camera');
  await page.locator('[data-action="close-sphere-controls"]').click();
  await expect(page.locator('#toolbar-closed')).toBeVisible();
  await expect(page.locator('#sphere-first'), 'it is already up').toBeHidden();
});

test('a slow picture says it is on its way, and a failed one says so and can be tried again', async ({ page }) => {
  const answers: ((works: boolean) => void)[] = [];
  await page.route('**/roman_fort_sphere*', async (route) => {
    const works = await new Promise<boolean>((resolve) => answers.push(resolve));
    await (works ? route.continue() : route.abort());
  });
  await openAr(page);

  await page.locator('#sphere-first').click();
  await expect(page.locator('#sphere-opening')).toBeVisible();
  await expect(page.locator('#sphere-opening')).toHaveText('Getting the picture ready...');
  await expect(page.locator('#sphere-first'), 'one tap is enough').toBeHidden();
  await expect.poll(() => answers.length).toBe(1);
  answers[0](false);
  await expect(page.locator('#sphere-opening')).toBeHidden();
  await expect(page.locator('#sphere-message')).toContainText("couldn't be fetched");

  await page.locator('#sphere-built-in').getByRole('button', { name: 'Roman fort' }).click();
  await expect(page.locator('#sphere-message')).toHaveText('Getting the picture ready...');
  await expect.poll(() => answers.length).toBe(2);
  answers[1](true);
  await expect(page.locator('#sphere-bar')).toBeVisible();
  await expect(page.locator('#sphere-dialog')).toBeHidden();
});

test('the built-in 360 picture shows over the camera without a scene', async ({ page }) => {
  await openAr(page);
  await expect(page.locator('#toolbar-closed')).toBeVisible();
  await openPictureSheet(page);
  await shot(page, '17-picture-sheet');

  await page.locator('#sphere-built-in').getByRole('button', { name: 'Garden Sample 360' }).click();

  await expect(page.locator('#sphere-bar')).toBeVisible();
  await expect(page.locator('#sphere-hint')).toContainText('Put the middle here');
  await expect(page.locator('#toolbar-closed')).toBeHidden();
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(2_000);
  expect(await paintedPixels(page), 'the picture leaves gaps').toBeLessThan(412 * 915 * 0.8);
  await shot(page, '18-picture-over-the-camera');

  await page.locator('[data-action="close-sphere-controls"]').click();
  await expect(page.locator('#sphere-bar')).toBeHidden();
  await expect(page.locator('#toolbar-closed')).toBeVisible();
  expect(await paintedPixels(page), 'Done leaves the picture up').toBeGreaterThan(2_000);
  await page.locator('[data-action="show-sphere"]:visible').click();
  await page.locator('[data-action="remove-sphere"]').click();
  await expect.poll(() => paintedPixels(page)).toBe(0);
});

test('the right part of the picture appears when the phone turns', async ({ page }) => {
  await openAr(page);
  await showPicture(page, FOUR_SIDES);
  await expectMiddleOfScreen(page, FRONT);

  await turnPhoneTo(page, 270);
  await expectMiddleOfScreen(page, RIGHT);
  await turnPhoneTo(page, 180);
  await expectMiddleOfScreen(page, NOTHING);
  await turnPhoneTo(page, 90);
  await expectMiddleOfScreen(page, LEFT);
  await setOpacity(page, 50);
  await expectMiddleOfScreen(page, [LEFT[0], LEFT[1], LEFT[2], 128]);
  await setOpacity(page, 0);
  await expectMiddleOfScreen(page, NOTHING);
  await setOpacity(page, 100);

  await page.locator('[data-action="put-sphere-middle"]').click();
  await expectMiddleOfScreen(page, FRONT);
  await expect(page.locator('#sphere-hint')).toHaveText('');
});

test('what is behind shows through the picture in the right strength', async ({ page }) => {
  await openAr(page);
  await showPicture(page, FOUR_SIDES);
  await page.addStyleTag({ content: '#camera { visibility: hidden } .ar { background: rgb(0, 0, 100) !important }' });
  await expectMiddleOfScreen(page, FRONT);
  expect(difference(await screenPixel(page, 206, 457), FRONT)).toBeLessThan(5);

  await turnPhoneTo(page, 270);
  await expectMiddleOfScreen(page, RIGHT);
  expect(difference(await screenPixel(page, 206, 457), [20, 90, 80, 255])).toBeLessThan(5);

  await turnPhoneTo(page, 180);
  await expectMiddleOfScreen(page, NOTHING);
  expect(difference(await screenPixel(page, 206, 457), [0, 0, 100, 255])).toBeLessThan(5);
});

test('the picture has no fringe where it ends and no line at its seam', async ({ page }) => {
  await openAr(page);
  await showPicture(page, [{ from: 0.25, to: 0.5, color: 'rgb(250, 250, 250)' }]);
  await expect.poll(async () => (await sceneRow(page))[0][3]).toBeGreaterThan(250);
  const edge = (await sceneRow(page)).filter(([, , , alpha]) => alpha >= 48 && alpha <= 224);
  expect(edge.length, 'the edge fades').toBeGreaterThan(20);
  for (const [red, green, blue] of edge) expect(Math.min(red, green, blue)).toBeGreaterThan(235);

  const grey: Pixel = [120, 130, 140, 255];
  await page.locator('[data-action="change-sphere"]').click();
  await choosePicture(page, everywhere('rgb(120, 130, 140)'));
  await expect(page.locator('#sphere-dialog')).toBeHidden();
  await turnPhoneTo(page, 180);
  await expectMiddleOfScreen(page, grey);
  const worst = Math.max(...(await sceneRow(page)).map((pixel) => difference(pixel, grey)));
  expect(worst, 'one even colour across the seam').toBeLessThan(3);
});

test('objects stay in front of the picture and can still be tapped', async ({ page }) => {
  await openAr(page);
  await createScene(page, 'Behind');
  await placeCube(page);
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(500);
  const purple: Pixel = [230, 20, 230, 255];
  await showPicture(page, everywhere('rgb(230, 20, 230)'));

  await expect.poll(async () => difference((await sceneRow(page, 0.68))[5], purple)).toBeLessThan(5);
  const row = await sceneRow(page, 0.68);
  const cube = row[Math.floor(row.length / 2)];
  expect(difference(cube, purple), 'the cube covers the picture').toBeGreaterThan(40);
  expect(cube[3]).toBe(255);
  await shot(page, '19-picture-behind-an-object');

  await page.locator('[data-action="close-sphere-controls"]').click();
  await page.locator('[data-action="clear-selection"]').click();
  await expect(page.locator('#toolbar-selected')).toBeHidden();
  await page.mouse.click(206, 915 * 0.68);
  await expect(page.locator('#selected-name')).toHaveText('Meter Cube');
});

test('the smoothed edges of an object keep its colour', async ({ page }) => {
  await openAr(page);
  await createScene(page, 'Edges');
  await placeCube(page);
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(500);

  const edges = await page.evaluate(
    () =>
      new Promise<{ smoothed: boolean; found: number; dark: number }>((resolve, reject) => {
        requestAnimationFrame(() => {
          const scene = document.querySelector<HTMLCanvasElement>('#scene');
          const smoothed = scene?.getContext('webgl2')?.getContextAttributes()?.antialias === true;
          const copy = document.createElement('canvas');
          const flat = copy.getContext('2d');
          if (!scene || !flat) {
            reject(new Error('No canvas'));
            return;
          }
          copy.width = scene.width;
          copy.height = scene.height;
          flat.drawImage(scene, 0, 0);
          const { data } = flat.getImageData(0, 0, copy.width, copy.height);
          const light = (pixel: number) => data[pixel * 4] + data[pixel * 4 + 1] + data[pixel * 4 + 2];
          const aboveTheShadow = copy.width * Math.floor(copy.height * 0.66);
          let found = 0;
          let dark = 0;
          for (let pixel = copy.width; pixel < aboveTheShadow; pixel++) {
            const alpha = data[pixel * 4 + 3];
            if (alpha < 48 || alpha > 160) continue;
            const beside = [pixel - 1, pixel + 1, pixel + copy.width];
            const solid = beside.find((next) => data[next * 4 + 3] === 255);
            if (solid === undefined) continue;
            found++;
            if (light(pixel) < light(solid) * 0.7) dark++;
          }
          resolve({ smoothed, found, dark });
        });
      }),
  );

  expect(edges.found > 0, 'edges fade only when the browser smooths them').toBe(edges.smoothed);
  expect(edges.dark).toBeLessThanOrEqual(edges.found * 0.2);
});

test('a chosen picture is offered again after a reload, until it is removed', async ({ page }) => {
  await openAr(page);
  await openPictureSheet(page);
  await expect(page.locator('#sphere-kept')).toBeHidden();
  const kept = said(page, 'picture kept on this phone=true');
  await choosePicture(page, FOUR_SIDES);
  await kept;
  await setOpacity(page, 40);
  await expectMiddleOfScreen(page, [FRONT[0], FRONT[1], FRONT[2], 102]);
  await page.waitForTimeout(700);

  await page.reload();
  await holdPhoneUpright(page);
  const found = said(page, 'kept picture found=true');
  await startAr(page);
  await found;
  await waitForNoticesToGo(page);
  expect(await paintedPixels(page), 'nothing covers the camera until it is asked for').toBe(0);
  await openPictureSheet(page);
  await shot(page, '20-picture-from-last-time');
  await page.locator('[data-action="show-kept-sphere"]').click();
  await expect(page.locator('#sphere-opacity-text')).toHaveText('40%');
  await expect(page.locator('#sphere-hint')).toContainText('Put the middle here');
  await expectMiddleOfScreen(page, [FRONT[0], FRONT[1], FRONT[2], 102]);

  const deleted = said(page, 'picture deleted from this phone=true');
  await page.locator('[data-action="remove-sphere"]').click();
  await deleted;
  await expectMiddleOfScreen(page, NOTHING);
  await page.reload();
  const gone = said(page, 'kept picture found=false');
  await startAr(page);
  await gone;
  await openPictureSheet(page);
  await expect(page.locator('#sphere-kept')).toBeHidden();
});

test('the picture is drawn again after the phone takes the graphics away', async ({ page }) => {
  await openAr(page);
  await showPicture(page, FOUR_SIDES);
  await expectMiddleOfScreen(page, FRONT);

  const back = said(page, 'the picture is back');
  await loseAndRestoreGraphics(page);
  await back;

  await expectMiddleOfScreen(page, FRONT);
});

test('a picture that cannot be drawn again is not claimed to be on the screen', async ({ page }) => {
  await openAr(page);
  await showPicture(page, FOUR_SIDES);
  await expectMiddleOfScreen(page, FRONT);
  await page.evaluate(() => {
    URL.createObjectURL = () => 'blob:gone';
  });

  await loseAndRestoreGraphics(page);

  await expect(page.locator('#sphere-message')).toContainText("couldn't show the picture");
  await expect(page.locator('#sphere-bar')).toBeHidden();
});

test('a file that is no 360 picture gets a kind message', async ({ page }) => {
  await openAr(page);
  await openPictureSheet(page);
  const message = page.locator('#sphere-message');

  await pickFile(page, 'package.json');
  await expect(message).toContainText("couldn't be opened");
  await choosePicture(page, everywhere('rgb(10, 20, 30)'), { width: 64, height: 48 });
  await expect(message).toContainText('64 by 48');
  await expect(page.locator('#sphere-bar')).toBeHidden();
  expect(await paintedPixels(page)).toBe(0);

  await pickFile(page, GARDEN_FILE);
  await expect(page.locator('#sphere-bar')).toBeVisible();
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(2_000);
});

test('without storage the picture still shows, and the app says it was not kept', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(window, 'indexedDB', { get: () => undefined });
  });
  await openAr(page);

  await showPicture(page, FOUR_SIDES);

  await expectMiddleOfScreen(page, FRONT);
  await expect(page.locator('#sphere-hint')).toContainText("couldn't keep your picture");
  const tried = said(page, 'picture deleted from this phone=false');
  await page.locator('[data-action="remove-sphere"]').click();
  await tried;
  await expect(page.locator('#sphere-bar')).toBeHidden();
  await page.waitForTimeout(300);
  await expect(page.locator('#sphere-dialog')).toBeHidden();
});

test('the app opens and shows the built-in pictures without internet', async ({ page, context }) => {
  await page.goto('./');
  await page.evaluate(async () => {
    await navigator.serviceWorker.ready;
  });
  await page.reload();
  await expect.poll(() => page.evaluate(() => navigator.serviceWorker.controller !== null)).toBe(true);
  const kept = await page.evaluate(async () => {
    const caught = await Promise.all((await caches.keys()).map(async (name) => (await caches.open(name)).keys()));
    return caught.flat().map((request) => request.url);
  });
  for (const name of ['roman_fort_sphere', 'sample_garden_sphere']) {
    const copies = kept.filter((url) => url.includes(name));
    expect(copies, `${name} is kept for offline use`).toHaveLength(1);
  }
  await context.setOffline(true);
  await page.reload();
  await startAr(page);
  await openPictureSheet(page);

  await page.locator('#sphere-built-in').getByRole('button', { name: 'Roman fort' }).click();

  await expect(page.locator('#sphere-bar')).toBeVisible();
  await context.setOffline(false);
});

test('a recording notes that a picture was on, but never its name', async ({ page }) => {
  await page.goto('./');
  await holdPhoneUpright(page);
  await page.getByRole('button', { name: 'Record a problem' }).click();
  await page.locator('[data-record="record-start"]').click();
  await startAr(page);
  await waitForNoticesToGo(page);
  await showPicture(page, FOUR_SIDES);
  await page.locator('[data-record="record-stop"]').click();
  await expect(page.locator('#capture-dialog')).toBeVisible();

  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.locator('[data-record="capture-save"]').click(),
  ]);

  const files = unzip(await downloadedBytes(download));
  expect(files.get('capture_metadata.json')).toContain('on source=chosen size=64x32 opacity=100% turn_deg=');
  const everything = [...files.values()].join('\n');
  expect(everything).not.toContain(FILE_NAME);
  expect(everything).not.toContain('Secret');
});

for (const [name, width, height] of [
  ['21-picture-on-a-narrow-phone', 360, 740],
  ['22-picture-in-landscape', 740, 360],
] as const) {
  test(`the picture controls fit a phone of ${width} by ${height}`, async ({ page }) => {
    await page.setViewportSize({ width, height });
    await openAr(page);
    await showPicture(page, FOUR_SIDES);

    const controls = await page.locator('#sphere-bar button, #sphere-opacity').evaluateAll((all) =>
      all.map((control) => {
        const { left, right, top, bottom } = control.getBoundingClientRect();
        return { left, right, top, bottom };
      }),
    );
    expect(controls).toHaveLength(7);
    for (const box of controls) {
      expect(box.left).toBeGreaterThanOrEqual(0);
      expect(box.right).toBeLessThanOrEqual(width);
      expect(box.bottom).toBeLessThanOrEqual(height);
      expect(box.right - box.left).toBeGreaterThanOrEqual(43.5);
      expect(box.bottom - box.top).toBeGreaterThanOrEqual(43.5);
    }
    const bar = await page.locator('#sphere-bar').boundingBox();
    expect(bar?.height ?? height, 'the view stays mostly free').toBeLessThan(height * 0.45);
    await shot(page, name);
  });
}
