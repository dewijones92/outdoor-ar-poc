import type { Page } from '@playwright/test';

export interface TurningWorld {
  readonly lensDegrees: number;
  readonly delayMs: number;
}

// A phone that a person turns and stops again and again. Its camera picture is drawn from a made-up panorama with a
// known lens angle, and shows where the phone pointed `delayMs` ago. It replaces what the page gets from the camera's
// video, so the real camera code, canvas and storage are used.
export async function turnInAMadeUpWorld(page: Page, world: TurningWorld): Promise<void> {
  await page.addInitScript(({ lensDegrees, delayMs }) => {
    const width = 320;
    const height = 240;
    const pixelsPerDegree = 8;
    const pixelsPerRadian = (pixelsPerDegree * 180) / Math.PI;
    const focal = width / 2 / Math.tan((lensDegrees * Math.PI) / 360);

    let seed = 1;
    const random = () => {
      seed = (seed * 16_807) % 2_147_483_647;
      return seed / 2_147_483_647;
    };
    const panorama = document.createElement('canvas');
    panorama.width = 200 * pixelsPerDegree;
    panorama.height = Math.ceil((height / focal) * pixelsPerRadian);
    const paint = panorama.getContext('2d', { willReadFrequently: true });
    const picture = document.createElement('canvas');
    picture.width = width;
    picture.height = height;
    const flat = picture.getContext('2d', { willReadFrequently: true });
    if (!paint || !flat) throw new Error('No 2D canvas');
    paint.fillStyle = 'rgb(128, 128, 128)';
    paint.fillRect(0, 0, panorama.width, panorama.height);
    for (let blotch = 0; blotch < 5_000; blotch++) {
      const side = 6 + 90 * random() ** 3;
      const grey = Math.round(30 + 200 * random());
      paint.fillStyle = `rgb(${grey}, ${grey}, ${grey})`;
      paint.fillRect(random() * panorama.width - side / 2, random() * panorama.height - side / 2, side, side);
    }

    const turnedRightBy = (atMs: number) => {
      const legs = Math.max(atMs, 0) / 3_200;
      const share = Math.min(Math.max((legs % 1) * 3.2 - 0.4, 0), 1);
      const eased = share * share * (3 - 2 * share);
      return 22 * (Math.floor(legs) % 2 === 0 ? eased : 1 - eased);
    };

    // Each column of a flat picture looks along one direction. The further it is from the middle, the further away the
    // picture plane is there, so the same height on the picture covers less of what is out there.
    const drawPicture = (atMs: number) => {
      const yaw = turnedRightBy(atMs);
      for (let x = 0; x < width; x += 2) {
        const across = (x + 1 - width / 2) / focal;
        const aside = Math.atan(across);
        const middle = (yaw + (aside * 180) / Math.PI + 90) * pixelsPerDegree;
        const wide = (2 / focal) * Math.cos(aside) ** 2 * pixelsPerRadian;
        const high = (height / focal) * Math.cos(aside) * pixelsPerRadian;
        flat.drawImage(panorama, middle - wide / 2, (panorama.height - high) / 2, wide, high, x, 0, 2, height);
      }
    };

    const waiting = new Map<number, VideoFrameRequestCallback>();
    let lastHandle = 0;
    HTMLVideoElement.prototype.requestVideoFrameCallback = (callback) => {
      lastHandle++;
      waiting.set(lastHandle, callback);
      return lastHandle;
    };
    HTMLVideoElement.prototype.cancelVideoFrameCallback = (handle) => void waiting.delete(handle);
    Object.defineProperty(HTMLVideoElement.prototype, 'videoWidth', { get: () => width });
    Object.defineProperty(HTMLVideoElement.prototype, 'videoHeight', { get: () => height });
    const drawImage = CanvasRenderingContext2D.prototype.drawImage as unknown as (...details: unknown[]) => void;
    CanvasRenderingContext2D.prototype.drawImage = function (this: CanvasRenderingContext2D, ...details: unknown[]) {
      const [source, ...rest] = details;
      drawImage.call(this, source instanceof HTMLVideoElement ? picture : source, ...rest);
    };

    // A phone reads its motion sensors on time, however long the page is busy, and hands over every reading after that.
    let lastReadingMs = performance.now();
    const handOverReadings = () => {
      for (; lastReadingMs <= performance.now(); lastReadingMs += 16) {
        const alpha = (360 - turnedRightBy(lastReadingMs)) % 360;
        const turn = new DeviceOrientationEvent('deviceorientation', { alpha, beta: 90, gamma: 0, absolute: false });
        Object.defineProperty(turn, 'timeStamp', { value: lastReadingMs });
        window.dispatchEvent(turn);
      }
    };

    const step = () => {
      requestAnimationFrame(step);
      handOverReadings();
      if (waiting.size === 0) return;
      const shownAtMs = performance.now();
      drawPicture(shownAtMs - delayMs);
      const callbacks = [...waiting.values()];
      waiting.clear();
      callbacks.forEach((callback) => callback(shownAtMs, {} as VideoFrameCallbackMetadata));
    };
    requestAnimationFrame(step);
  }, world);
}
