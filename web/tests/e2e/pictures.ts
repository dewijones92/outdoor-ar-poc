import { expect, type Page } from '@playwright/test';

export type Pixel = readonly [red: number, green: number, blue: number, alpha: number];

export interface Band {
  readonly from: number;
  readonly to: number;
  readonly color: string;
}

export const FILE_NAME = 'Secret place.png';
const ACROSS_THE_CUBE = 0.66;

export const FRONT: Pixel = [200, 40, 40, 255];
export const RIGHT: Pixel = [40, 180, 60, 128];
export const LEFT: Pixel = [40, 60, 200, 255];

export const FOUR_SIDES: readonly Band[] = [
  { from: 0.125, to: 0.375, color: 'rgb(40, 60, 200)' },
  { from: 0.375, to: 0.625, color: 'rgb(200, 40, 40)' },
  { from: 0.625, to: 0.875, color: 'rgba(40, 180, 60, 0.5)' },
];

export function everywhere(color: string): readonly Band[] {
  return [{ from: 0, to: 1, color }];
}

export async function openPictureSheet(page: Page): Promise<void> {
  await page.locator('[data-action="show-sphere"]:visible').click();
  await expect(page.locator('#sphere-dialog')).toBeVisible();
}

export async function choosePicture(
  page: Page,
  bands: readonly Band[],
  size: { readonly width: number; readonly height: number } = { width: 64, height: 32 },
): Promise<void> {
  await page.locator('#sphere-file').evaluate(
    async (input, wanted) => {
      const canvas = document.createElement('canvas');
      canvas.width = wanted.size.width;
      canvas.height = wanted.size.height;
      const flat = canvas.getContext('2d');
      if (!flat) throw new Error('No 2D canvas');
      for (const band of wanted.bands) {
        flat.fillStyle = band.color;
        flat.fillRect(band.from * canvas.width, 0, (band.to - band.from) * canvas.width, canvas.height);
      }
      const png = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/png'));
      if (!png) throw new Error('No PNG');
      const transfer = new DataTransfer();
      transfer.items.add(new File([png], wanted.name, { type: 'image/png' }));
      (input as HTMLInputElement).files = transfer.files;
      input.dispatchEvent(new Event('change'));
    },
    { bands, size, name: FILE_NAME },
  );
}

export async function showPicture(page: Page, bands: readonly Band[], opacityPercent = 100): Promise<void> {
  await openPictureSheet(page);
  await choosePicture(page, bands);
  await expect(page.locator('#sphere-bar')).toBeVisible();
  await expect(page.locator('#sphere-dialog')).toBeHidden();
  await setOpacity(page, opacityPercent);
}

export async function setOpacity(page: Page, percent: number): Promise<void> {
  await page.locator('#sphere-opacity').fill(String(percent));
  await expect(page.locator('#sphere-opacity-text')).toHaveText(`${percent}%`);
}

export async function sceneRow(page: Page, heightShare = 0.5): Promise<Pixel[]> {
  const numbers = await page.evaluate(
    (share) =>
      new Promise<number[]>((resolve, reject) => {
        requestAnimationFrame(() => {
          const scene = document.querySelector<HTMLCanvasElement>('#scene');
          const copy = document.createElement('canvas');
          copy.width = scene?.width ?? 1;
          copy.height = 1;
          const flat = copy.getContext('2d');
          if (!scene || !flat) {
            reject(new Error('No canvas'));
            return;
          }
          flat.drawImage(scene, 0, -Math.floor(scene.height * share));
          resolve([...flat.getImageData(0, 0, copy.width, 1).data]);
        });
      }),
    heightShare,
  );
  const pixels: Pixel[] = [];
  for (let at = 0; at < numbers.length; at += 4) {
    pixels.push([numbers[at], numbers[at + 1], numbers[at + 2], numbers[at + 3]]);
  }
  return pixels;
}

const DARKER_THAN_A_SOFT_SPOT = 90;

export interface ShadowsOnScreen {
  readonly darkest: number;
  readonly pixels: number;
  readonly columnsWithoutSun: readonly number[];
}

// A shadow is black with nothing else in it, so how dark it is is how solid it is, from 0 to 255.
export async function shadowsOnScreen(page: Page): Promise<ShadowsOnScreen> {
  return page.evaluate(
    (darkerThanASoftSpot) =>
      new Promise<ShadowsOnScreen>((resolve, reject) => {
        requestAnimationFrame(() => {
          const scene = document.querySelector<HTMLCanvasElement>('#scene');
          const copy = document.createElement('canvas');
          copy.width = scene?.width ?? 1;
          copy.height = scene?.height ?? 1;
          const flat = copy.getContext('2d');
          if (!scene || !flat) {
            reject(new Error('No canvas'));
            return;
          }
          flat.drawImage(scene, 0, 0);
          const { data } = flat.getImageData(0, 0, copy.width, copy.height);
          let darkest = 0;
          let pixels = 0;
          const columns = new Set<number>();
          for (let at = 0; at < data.length; at += 4) {
            const isShadow = data[at + 3] > 0 && data[at] + data[at + 1] + data[at + 2] === 0;
            if (!isShadow) continue;
            pixels++;
            darkest = Math.max(darkest, data[at + 3]);
            if (data[at + 3] > darkerThanASoftSpot) columns.add((at / 4) % copy.width);
          }
          resolve({ darkest, pixels, columnsWithoutSun: [...columns] });
        });
      }),
    DARKER_THAN_A_SOFT_SPOT,
  );
}

export async function cubeOnScreen(page: Page): Promise<{ middle: number; width: number }> {
  const row = await sceneRow(page, ACROSS_THE_CUBE);
  const columns = row.flatMap(([, , , alpha], column) => (alpha > 128 ? [column] : []));
  if (columns.length === 0) return { middle: Number.NaN, width: 0 };
  const first = columns[0];
  const last = columns[columns.length - 1];
  return { middle: (first + last) / 2, width: last - first + 1 };
}

export async function expectCubeAt(page: Page, wanted: number, tolerance: number): Promise<void> {
  const farOff = async () => Math.abs((await cubeOnScreen(page)).middle - wanted);
  await expect.poll(farOff, { message: `the cube is about ${wanted} pixels from the left` }).toBeLessThan(tolerance);
}

export function difference(first: Pixel, second: Pixel): number {
  return Math.max(...first.map((value, channel) => Math.abs(value - second[channel])));
}

export async function expectMiddleOfScreen(page: Page, wanted: Pixel): Promise<void> {
  const farOff = async () => {
    const row = await sceneRow(page);
    return difference(row[Math.floor(row.length / 2)], wanted);
  };
  await expect.poll(farOff, { message: `the middle of the screen is about ${wanted.join(', ')}` }).toBeLessThan(5);
}

export async function screenPixel(page: Page, x: number, y: number): Promise<Pixel> {
  const png = await page.screenshot({ animations: 'disabled' });
  const [red, green, blue, alpha] = await page.evaluate(
    async ({ base64, left, top }) => {
      const image = new Image();
      image.src = `data:image/png;base64,${base64}`;
      await image.decode();
      const copy = document.createElement('canvas');
      copy.width = 1;
      copy.height = 1;
      const flat = copy.getContext('2d');
      if (!flat) throw new Error('No 2D canvas');
      flat.drawImage(image, -left, -top);
      return [...flat.getImageData(0, 0, 1, 1).data];
    },
    { base64: png.toString('base64'), left: x, top: y },
  );
  return [red, green, blue, alpha];
}
