import { expect, type Download, type Page } from '@playwright/test';

export const SHOTS = 'test-results/screenshots';

type HeldWindow = Window & { heldAlpha?: number };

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
    window.setInterval(() => {
      const pose = { alpha: held.heldAlpha ?? 0, beta: 90, gamma: 0 };
      window.dispatchEvent(new DeviceOrientationEvent('deviceorientation', { ...pose, absolute: false }));
      window.dispatchEvent(new DeviceOrientationEvent('deviceorientationabsolute', { ...pose, absolute: true }));
    }, 16);
  });
}

export async function allowMotionSensors(page: Page): Promise<void> {
  await page.addInitScript(() => {
    for (const sensor of [window.DeviceOrientationEvent, window.DeviceMotionEvent]) {
      Object.defineProperty(sensor, 'requestPermission', { configurable: true, value: async () => 'granted' });
    }
  });
}

export async function turnPhoneTo(page: Page, alpha: number): Promise<void> {
  await page.evaluate((next) => {
    (window as HeldWindow).heldAlpha = next;
  }, alpha);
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

export async function waitForNoticesToGo(page: Page): Promise<void> {
  await expect(page.locator('.notice')).toHaveCount(0, { timeout: 25_000 });
}

export async function placeCube(page: Page): Promise<void> {
  await waitForNoticesToGo(page);
  await page.locator('[data-action="show-assets"]').click();
  await page.locator('#assets-dialog').getByRole('button', { name: 'Meter Cube' }).click();
  const box = await page.locator('#scene').boundingBox();
  if (!box) throw new Error('No canvas box');
  await page.mouse.click(box.x + box.width / 2, box.y + box.height * 0.7);
  await expect(page.locator('#selected-name')).toHaveText('Meter Cube');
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
