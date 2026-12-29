import { expect, type BrowserContext, type Download, type Page } from '@playwright/test';

export const SHOTS = 'test-results/screenshots';

type HeldWindow = Window & { heldAlpha?: number; heldBeta?: number };

export function logBrowser(page: Page): void {
  page.on('console', (message) => console.log(`[browser ${message.type()}] ${message.text()}`));
  page.on('pageerror', (error) => console.log(`[browser pageerror] ${error.message}`));
}

export async function shot(page: Page, id: string): Promise<void> {
  await page.screenshot({ path: `${SHOTS}/${id}.png`, animations: 'disabled' });
}

export async function holdPhoneUpright(page: Page): Promise<void> {
  await page.evaluate(() => {
    const held = window as HeldWindow;
    held.heldAlpha = 0;
    held.heldBeta = 90;
    window.setInterval(() => {
      const pose = { alpha: held.heldAlpha ?? 0, beta: held.heldBeta ?? 90, gamma: 0 };
      window.dispatchEvent(new DeviceOrientationEvent('deviceorientation', { ...pose, absolute: false }));
      window.dispatchEvent(new DeviceOrientationEvent('deviceorientationabsolute', { ...pose, absolute: true }));
    }, 16);
  });
}

// Only the date changes. The clock that pictures and sensors run on stays as it is.
export async function pretendItIs(page: Page, moment: string): Promise<void> {
  await page.addInitScript((wantedMs) => {
    const realNow = Date.now.bind(Date);
    const shiftMs = wantedMs - realNow();
    Date.now = () => realNow() + shiftMs;
  }, Date.parse(moment));
}

export async function allowMotionSensors(page: Page): Promise<void> {
  await page.addInitScript(() => {
    for (const sensor of [window.DeviceOrientationEvent, window.DeviceMotionEvent]) {
      Object.defineProperty(sensor, 'requestPermission', { configurable: true, value: async () => 'granted' });
    }
  });
}

export async function turnPhoneTo(page: Page, alpha: number, beta = 90): Promise<void> {
  await page.evaluate(
    ({ nextAlpha, nextBeta }) => {
      const held = window as HeldWindow;
      held.heldAlpha = nextAlpha;
      held.heldBeta = nextBeta;
    },
    { nextAlpha: alpha, nextBeta: beta },
  );
  await page.waitForTimeout(700);
}

export async function setHidden(page: Page, hidden: boolean): Promise<void> {
  await page.evaluate((isHidden) => {
    Object.defineProperty(document, 'hidden', { configurable: true, value: isHidden });
    Object.defineProperty(document, 'visibilityState', { configurable: true, value: isHidden ? 'hidden' : 'visible' });
    document.dispatchEvent(new Event('visibilitychange'));
  }, hidden);
}

export async function startAr(page: Page): Promise<void> {
  await page.locator('#start-button').click();
  await expect(page.locator('#ar')).toBeVisible();
}

export async function createScene(page: Page, name: string): Promise<void> {
  await page.locator('[data-action="new-scene"]').click();
  await page.locator('#new-scene-name').fill(name);
  await page.locator('#new-scene-form button').click();
  await expect(page.locator('#scene-name')).toHaveText(name);
}

export interface Place {
  readonly latitude: number;
  readonly longitude: number;
  readonly accuracy: number;
}

async function getSecondFix(page: Page, context: BrowserContext, place: Place): Promise<void> {
  await page.waitForTimeout(1_200);
  await context.setGeolocation(place);
}

export async function saveSpot(page: Page, context: BrowserContext, place: Place): Promise<void> {
  await getSecondFix(page, context, place);
  await expect(page.locator('#scene-status')).toContainText('Spot saved', { timeout: 30_000 });
}

export async function openSavedScene(
  page: Page,
  context: BrowserContext,
  scene: { readonly name: string; readonly objects: number },
  place: Place,
): Promise<void> {
  await page.locator('[data-action="show-scenes"]').click();
  const saved = page.locator('#scene-list li').filter({ hasText: scene.name });
  await expect(saved).toContainText(`${scene.objects} obj`);
  await saved.getByRole('button', { name: 'Open' }).click();
  await expect(page.locator('#scene-name')).toHaveText(scene.name);
  await getSecondFix(page, context, place);
  await expect(page.locator('#scene-status')).toContainText('is at its saved spot', { timeout: 30_000 });
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(500);
}

export async function waitForNoticesToGo(page: Page): Promise<void> {
  await expect(page.locator('.notice')).toHaveCount(0, { timeout: 25_000 });
}

export async function placeObject(page: Page, name: string, across = 0.5, down = 0.7): Promise<void> {
  await waitForNoticesToGo(page);
  await page.locator('[data-action="show-assets"]').click();
  await page.locator('#assets-dialog').getByRole('button', { name }).click();
  const box = await page.locator('#scene').boundingBox();
  if (!box) throw new Error('No canvas box');
  await page.mouse.click(box.x + box.width * across, box.y + box.height * down);
  await expect(page.locator('#selected-name')).toHaveText(name);
}

export async function placeCube(page: Page): Promise<void> {
  await placeObject(page, 'Meter Cube');
}

export async function matchTheCameraByHand(page: Page, degrees: number): Promise<void> {
  const box = await page.locator('#scene').boundingBox();
  if (!box) throw new Error('No canvas box');
  const picture = await page.locator('#camera').evaluate((video) => {
    const { videoWidth, videoHeight } = video as HTMLVideoElement;
    return { width: videoWidth, height: videoHeight };
  });
  const cover = Math.max(box.width / picture.width, box.height / picture.height);
  const longSide = Math.max(picture.width, picture.height) * cover;
  const radians = (angle: number) => (angle * Math.PI) / 180;
  const focal = longSide / (2 * Math.tan(radians(degrees / 2)));
  const middle = { x: box.x + box.width / 2, y: box.y + box.height / 2 };
  await page.mouse.click(middle.x, middle.y);
  await expect(page.locator('#lens-words')).toContainText('near the edge');
  await turnPhoneTo(page, 340);
  await page.mouse.click(middle.x - focal * Math.tan(radians(20)), middle.y);
  await expect(page.locator('#lens-words')).toContainText('Camera view matched');
}

export async function downloadedBytes(download: Download): Promise<Uint8Array> {
  const pieces: Uint8Array[] = [];
  for await (const piece of await download.createReadStream()) pieces.push(piece as Uint8Array);
  const bytes = new Uint8Array(pieces.reduce((total, piece) => total + piece.length, 0));
  let at = 0;
  for (const piece of pieces) {
    bytes.set(piece, at);
    at += piece.length;
  }
  return bytes;
}

export function unzip(bytes: Uint8Array): Map<string, string> {
  const localHeader = 0x04034b50;
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  const decoder = new TextDecoder();
  const files = new Map<string, string>();
  let at = 0;
  while (view.getUint32(at, true) === localHeader) {
    const size = view.getUint32(at + 18, true);
    const nameEnd = at + 30 + view.getUint16(at + 26, true);
    const start = nameEnd + view.getUint16(at + 28, true);
    files.set(decoder.decode(bytes.subarray(at + 30, nameEnd)), decoder.decode(bytes.subarray(start, start + size)));
    at = start + size;
  }
  return files;
}

export async function paintedPixels(page: Page): Promise<number> {
  return page.evaluate(
    () =>
      new Promise<number>((resolve) => {
        requestAnimationFrame(() => {
          const scene = document.querySelector<HTMLCanvasElement>('#scene');
          const copy = document.createElement('canvas');
          copy.width = scene?.width ?? 1;
          copy.height = scene?.height ?? 1;
          const flat = copy.getContext('2d');
          if (!scene || !flat) {
            resolve(0);
            return;
          }
          flat.drawImage(scene, 0, 0);
          const pixels = flat.getImageData(0, 0, copy.width, copy.height).data;
          let painted = 0;
          for (let index = 3; index < pixels.length; index += 4) if (pixels[index] > 0) painted++;
          resolve(painted);
        });
      }),
  );
}

export async function loseAndRestoreGraphics(page: Page): Promise<void> {
  const lost = page.waitForEvent('console', (message) => message.text().includes('graphics context was lost'));
  const extension = await page.evaluateHandle(() => {
    const gl = document.querySelector<HTMLCanvasElement>('#scene')?.getContext('webgl2');
    const found = gl?.getExtension('WEBGL_lose_context');
    if (!found) throw new Error('No WEBGL_lose_context');
    found.loseContext();
    return found;
  });
  await lost;
  const back = page.waitForEvent('console', (message) => message.text().includes('graphics context is back'));
  await extension.evaluate((found) => found.restoreContext());
  await back;
}
