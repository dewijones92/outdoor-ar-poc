import { expect, test, type Page } from '@playwright/test';
import { changeWorld, endSessionFromOutside, fakeXrFacts, findTheGround, installFakeXr, startWalking } from './fakeXr';
import {
  createScene,
  downloadedBytes,
  holdPhoneUpright,
  logBrowser,
  placeCube,
  setHidden,
  shot,
  startAr,
  waitForNoticesToGo,
} from './phone';
import { cubeOnScreen, difference, type Pixel } from './pictures';

const HERE = { latitude: 52.34567, longitude: -4.76543, accuracy: 4 };
const WIDTH = 412;
const HEIGHT = 915;
const LEFT_OF_CAMERA: Pixel = [40, 60, 200, 255];
const RIGHT_OF_CAMERA: Pixel = [90, 90, 90, 255];
const EXIF = 0xe1;
const PICTURE_DATA = 0xda;

test.use({ viewport: { width: WIDTH, height: HEIGHT }, geolocation: HERE, hasTouch: true });

test.beforeEach(({ page }) => logBrowser(page));

// A camera held upright that sees blue on the left and grey on the right.
async function showTwoColours(page: Page): Promise<void> {
  await page.addInitScript(() => {
    const picture = document.createElement('canvas');
    picture.width = 720;
    picture.height = 1_280;
    const paint = picture.getContext('2d');
    if (!paint) throw new Error('No 2D canvas');
    window.setInterval(() => {
      paint.fillStyle = 'rgb(40, 60, 200)';
      paint.fillRect(0, 0, 360, 1_280);
      paint.fillStyle = 'rgb(90, 90, 90)';
      paint.fillRect(360, 0, 360, 1_280);
    }, 60);
    navigator.mediaDevices.getUserMedia = async () => picture.captureStream(15);
  });
}

async function openWithACube(page: Page): Promise<void> {
  await showTwoColours(page);
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  const cameraWidth = () => page.locator('#camera').evaluate((video) => (video as HTMLVideoElement).videoWidth);
  await expect.poll(cameraWidth).toBe(720);
  await createScene(page, 'Photo');
  await placeCube(page);
}

const photoButton = (page: Page) => page.locator('[data-action="take-photo"]');

async function takePhoto(page: Page): Promise<void> {
  await photoButton(page).click();
  await expect(page.locator('#photo-dialog')).toBeVisible();
  await expect(page.locator('#photo-picture')).toBeVisible();
}

interface PhotoFacts {
  readonly width: number;
  readonly height: number;
  readonly corners: readonly Pixel[];
  readonly cube: { readonly middle: number; readonly width: number };
  readonly yellowPixels: number;
}

async function readPhoto(page: Page): Promise<PhotoFacts> {
  return page.locator('#photo-picture').evaluate(async (found) => {
    const image = found as HTMLImageElement;
    await image.decode();
    const copy = document.createElement('canvas');
    copy.width = image.naturalWidth;
    copy.height = image.naturalHeight;
    const flat = copy.getContext('2d');
    if (!flat) throw new Error('No 2D canvas');
    flat.drawImage(image, 0, 0);
    const { width, height } = copy;
    const at = (across: number, down: number) => {
      const [red, green, blue, alpha] = flat.getImageData(width * across, height * down, 1, 1).data;
      return [red, green, blue, alpha] as const;
    };
    const row = flat.getImageData(0, Math.floor(height * 0.66), width, 1).data;
    const teal: number[] = [];
    for (let x = 0; x < width; x++) {
      const [red, green, blue] = row.slice(x * 4, x * 4 + 3);
      if (green > red + 30 && green > 100 && blue < green + 40) teal.push(x);
    }
    const { data } = flat.getImageData(0, 0, width, height);
    let yellowPixels = 0;
    for (let index = 0; index < data.length; index += 4) {
      const [red, green, blue] = [data[index], data[index + 1], data[index + 2]];
      if (red > 170 && green > 130 && red - blue > 60) yellowPixels++;
    }
    const first = teal[0] ?? 0;
    const last = teal[teal.length - 1] ?? 0;
    return {
      width,
      height,
      corners: [at(0.05, 0.03), at(0.95, 0.03), at(0.05, 0.97), at(0.95, 0.97)],
      cube: { middle: (first + last) / 2 / width, width: teal.length / width },
      yellowPixels,
    };
  });
}

function partsOfJpeg(bytes: Uint8Array): number[] {
  const parts: number[] = [];
  let at = 2;
  while (at + 4 < bytes.length && bytes[at] === 0xff && bytes[at + 1] !== PICTURE_DATA) {
    parts.push(bytes[at + 1]);
    at += 2 + bytes[at + 2] * 256 + bytes[at + 3];
  }
  expect(bytes[at + 1], 'every part before the picture data was read').toBe(PICTURE_DATA);
  return parts;
}

async function whatIsStored(page: Page): Promise<string> {
  return page.evaluate(async () => {
    const lines = Object.entries(localStorage).map(([key, value]) => `${key}: ${/data:|blob:/.test(value)}`);
    for (const { name } of await indexedDB.databases()) {
      if (!name) continue;
      const database = await new Promise<IDBDatabase>((resolve, reject) => {
        const opening = indexedDB.open(name);
        opening.onsuccess = () => resolve(opening.result);
        opening.onerror = () => reject(opening.error);
      });
      for (const store of [...database.objectStoreNames]) {
        const count = await new Promise<number>((resolve, reject) => {
          const counting = database.transaction(store).objectStore(store).count();
          counting.onsuccess = () => resolve(counting.result);
          counting.onerror = () => reject(counting.error);
        });
        lines.push(`${name}/${store}: ${count}`);
      }
      database.close();
    }
    return lines.sort().join('\n');
  });
}

test('a photo shows the camera with the object in its place, and no buttons or selection ring', async ({ page }) => {
  await openWithACube(page);
  await expect(page.locator('#toolbar-selected')).toBeVisible();
  await takePhoto(page);
  await shot(page, '76-photo-sheet');

  const photo = await readPhoto(page);
  expect([photo.width, photo.height], "the part of the camera's own pixels that is on the screen").toEqual([576, 1_280]);
  const wanted = [LEFT_OF_CAMERA, RIGHT_OF_CAMERA, LEFT_OF_CAMERA, RIGHT_OF_CAMERA];
  photo.corners.forEach((corner, index) => {
    expect(difference(corner, wanted[index]), `corner ${index} is ${corner.join(', ')}`).toBeLessThan(24);
  });
  expect(photo.yellowPixels, 'the ring of the selected cube is yellow').toBeLessThan(20);

  await page.locator('#photo-dialog [data-close]').click();
  await expect(page.locator('#photo-dialog')).toBeHidden();
  await page.locator('[data-action="clear-selection"]').click();
  await expect(page.locator('#toolbar-selected')).toBeHidden();
  const onScreen = await cubeOnScreen(page);
  expect(Math.abs(photo.cube.middle - onScreen.middle / WIDTH)).toBeLessThan(0.015);
  expect(Math.abs(photo.cube.width - onScreen.width / WIDTH)).toBeLessThan(0.03);
});

test('a photo is saved without a place in it, and nothing of it stays in the app', async ({ page }) => {
  await openWithACube(page);
  await waitForNoticesToGo(page);
  const before = await whatIsStored(page);
  await takePhoto(page);
  const address = (await page.locator('#photo-picture').getAttribute('src')) ?? '';
  expect(address).toMatch(/^blob:/);

  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.locator('[data-action="save-photo"]').click(),
  ]);
  expect(download.suggestedFilename()).toMatch(/^outdoor-ar-photo_\d{8}_\d{6}\.jpg$/);
  await expect(page.locator('#photo-status')).toContainText('Downloads or Files');
  const bytes = await downloadedBytes(download);
  expect([bytes[0], bytes[1]], 'a JPEG picture').toEqual([0xff, 0xd8]);
  expect(partsOfJpeg(bytes), 'no Exif part, where a camera app writes the place').not.toContain(EXIF);
  const text = new TextDecoder('latin1').decode(bytes);
  for (const secret of ['52.345', '-4.765']) expect(text).not.toContain(secret);

  await page.locator('[data-action="delete-photo"]').click();
  await expect(page.locator('#photo-dialog')).toBeHidden();
  await expect(page.locator('#photo-picture')).not.toHaveAttribute('src');
  const stillThere = await page.evaluate((url) => fetch(url).then(() => true, () => false), address);
  expect(stillThere, 'the address of the picture leads nowhere now').toBe(false);
  expect(await whatIsStored(page)).toBe(before);
});

test('Share hands over the photo as a file, and saves it where a browser cannot share', async ({ page }) => {
  await page.addInitScript(() => {
    const seen = window as Window & { sharedFiles?: string[]; refusesFiles?: boolean };
    seen.sharedFiles = [];
    Object.defineProperty(navigator, 'canShare', { value: () => seen.refusesFiles !== true });
    Object.defineProperty(navigator, 'share', {
      value: async ({ files }: { files: File[] }) => {
        seen.sharedFiles?.push(...files.map((file) => `${file.type} ${file.size > 5_000}`));
      },
    });
  });
  await openWithACube(page);
  await takePhoto(page);

  await page.locator('[data-action="share-photo"]').click();
  await expect(page.locator('#photo-status')).toHaveText('Shared.');
  const shared = await page.evaluate(() => (window as Window & { sharedFiles?: string[] }).sharedFiles);
  expect(shared).toEqual(['image/jpeg true']);

  await page.evaluate(() => {
    (window as Window & { refusesFiles?: boolean }).refusesFiles = true;
  });
  await Promise.all([page.waitForEvent('download'), page.locator('[data-action="share-photo"]').click()]);
  await expect(page.locator('#photo-status')).toContainText("can't share a photo");
});

test('with the camera off the app says so and makes no photo', async ({ page }) => {
  await page.addInitScript(() => {
    navigator.mediaDevices.getUserMedia = async () => {
      throw new DOMException('Permission denied', 'NotAllowedError');
    };
  });
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await expect(page.locator('#access-card')).toBeVisible();

  await photoButton(page).click();

  await expect(page.locator('#photo-status')).toHaveText(
    'The camera is off, so there is no picture to take a photo of.',
  );
  await expect(page.locator('#photo-picture')).toBeHidden();
  await expect(page.locator('[data-action="share-photo"]')).toBeHidden();
  await page.locator('#photo-dialog [data-close]').click();
  await expect(page.locator('#photo-dialog')).toBeHidden();
});

test('while walking, Photo hides the controls for a screenshot and brings them back by itself', async ({ page }) => {
  await installFakeXr(page);
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await createScene(page, 'Walk');
  await startWalking(page);
  await findTheGround(page);
  await placeCube(page);
  const stop = page.locator('#walk-stop');
  const advice = page.locator('#photo-advice');

  await photoButton(page).click();
  await expect(advice).toContainText("Take a screenshot then, with your phone's own buttons");
  await expect(stop, 'the person can still read and stop').toBeVisible();
  await expect(stop).toBeHidden({ timeout: 8_000 });
  await expect(advice).toBeHidden();
  await expect(page.locator('.hud')).toBeHidden();
  await expect(page.locator('#toolbar-stack')).toBeHidden();
  await shot(page, '77-controls-hidden-for-a-screenshot');
  await expect(stop, 'they come back by themselves').toBeVisible({ timeout: 10_000 });
  await expect(page.locator('#selected-name')).toHaveText('Meter Cube');
  await expect(page.locator('#photo-dialog')).toBeHidden();
  const { requests, wishes } = await fakeXrFacts(page);
  expect(requests, 'no access to the camera is asked for').toEqual([['local', 'hit-test', 'dom-overlay']]);
  expect(wishes, 'and none is wished for').toEqual([['depth-sensing', 'light-estimation']]);

  const deleteButton = await page.locator('[data-action="delete-object"]').boundingBox();
  if (!deleteButton) throw new Error('The Delete button is not on the screen');
  await photoButton(page).click();
  await expect(stop).toBeHidden({ timeout: 8_000 });
  await page.touchscreen.tap(deleteButton.x + deleteButton.width / 2, deleteButton.y + deleteButton.height / 2);
  await expect(stop, 'a tap brings them back sooner').toBeVisible({ timeout: 1_500 });
  await page.waitForTimeout(500);
  await expect(page.locator('#selected-name'), 'and does not press the button that was there').toHaveText('Meter Cube');
  await stop.click();
  await expect(page.locator('#walk-start')).toBeVisible();
});

test('the controls come back at once when the walk ends or the app is hidden meanwhile', async ({ page }) => {
  await installFakeXr(page, { pausesPage: true });
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await startWalking(page);
  const stop = page.locator('#walk-stop');

  await photoButton(page).click();
  await expect(stop).toBeHidden({ timeout: 8_000 });
  await endSessionFromOutside(page);
  await expect(page.locator('#walk-start')).toBeVisible({ timeout: 2_000 });

  await startWalking(page);
  await changeWorld(page, { isTracked: false });
  await photoButton(page).click();
  await expect(stop).toBeHidden({ timeout: 8_000 });
  await setHidden(page, true);
  await setHidden(page, false);
  await expect(page.locator('#walk-start')).toBeVisible({ timeout: 2_000 });
});
