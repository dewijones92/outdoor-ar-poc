import { expect, test, type Page } from '@playwright/test';
import { holdPhoneUpright, logBrowser, shot, startAr, waitForNoticesToGo } from './phone';

test.use({ viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true });

test.beforeEach(({ page }) => logBrowser(page));

function pictureId(page: Page): Promise<string | null> {
  return page.evaluate(() => {
    const video = document.querySelector<HTMLVideoElement>('#camera');
    const stream = video?.srcObject;
    return stream instanceof MediaStream && video !== null && video.videoWidth > 0 ? stream.id : null;
  });
}

async function takeCameraAway(page: Page): Promise<void> {
  await page.evaluate(() => {
    const stream = document.querySelector<HTMLVideoElement>('#camera')?.srcObject;
    if (!(stream instanceof MediaStream)) throw new Error('No camera picture');
    stream.getVideoTracks()[0].dispatchEvent(new Event('ended'));
  });
}

function countMotionStops(page: Page): () => number {
  let stops = 0;
  page.on('console', (message) => {
    if (message.text().includes('[orientation] feed stopped')) stops++;
  });
  return () => stops;
}

function touchAction(page: Page, selector: string): Promise<string> {
  return page.locator(selector).evaluate((found) => getComputedStyle(found).touchAction);
}

test('a refused camera says how to allow it, and Try again brings it back', async ({ page }) => {
  await page.addInitScript(() => {
    const devices = navigator.mediaDevices;
    const real = devices.getUserMedia.bind(devices);
    let refusals = 1;
    devices.getUserMedia = async (wanted) => {
      if (refusals-- > 0) throw new DOMException('Permission denied', 'NotAllowedError');
      return real(wanted);
    };
  });
  const motionStops = countMotionStops(page);
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);

  const card = page.locator('#access-card');
  await expect(card).toContainText("The camera isn't allowed");
  await expect(card).toContainText('Tap Try again and choose Allow.');
  await waitForNoticesToGo(page);
  await expect(card).toBeVisible();
  await shot(page, '35-camera-not-allowed');
  await card.getByRole('button', { name: 'Try again' }).click();

  await expect(card).toBeHidden();
  await expect.poll(() => pictureId(page)).not.toBeNull();
  expect(motionStops(), 'motion that works must go on, or everything placed swings round').toBe(0);
});

test('a camera that another app took comes back by itself', async ({ page }) => {
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await expect.poll(() => pictureId(page)).not.toBeNull();
  const first = await pictureId(page);
  await page.waitForTimeout(5_500);

  await takeCameraAway(page);

  await expect.poll(async () => ![null, first].includes(await pictureId(page))).toBe(true);
  await expect(page.locator('#access-card')).toBeHidden();

  await takeCameraAway(page);

  await expect(page.locator('#access-card')).toContainText('The camera stopped');
});

test('refused motion sensors are explained, and Try again asks for them again', async ({ page }) => {
  await page.addInitScript(() => {
    const answers = ['denied', 'granted'];
    Object.assign(DeviceOrientationEvent, { requestPermission: async () => answers.shift() ?? 'granted' });
  });
  const motionStops = countMotionStops(page);
  await page.goto('./');
  await startAr(page);

  const card = page.locator('#access-card');
  await expect(card).toContainText("The view can't follow your phone");
  await card.getByRole('button', { name: 'Try again' }).click();

  await expect(card).toBeHidden();
  await expect.poll(motionStops).toBe(1);
});

test('motion readings that arrive after a refusal put the card away', async ({ page }) => {
  await page.addInitScript(() => {
    Object.assign(DeviceOrientationEvent, { requestPermission: async () => 'denied' });
  });
  await page.goto('./');
  await startAr(page);
  const card = page.locator('#access-card');
  await expect(card).toContainText("The view can't follow your phone");

  await holdPhoneUpright(page);

  await expect(card).toBeHidden();
});

test('the camera view turns zooming off, and the start page does not', async ({ page }) => {
  await page.goto('./');
  expect(await touchAction(page, 'body')).toBe('manipulation');

  await startAr(page);

  expect(await touchAction(page, '#ar')).toBe('none');
});

test('a button looks pressed while a finger is on it', async ({ page }) => {
  await page.goto('./');
  const start = page.locator('#start-button');
  await expect(start).toHaveCSS('filter', 'none');

  await start.hover();
  await page.mouse.down();

  await expect(start).toHaveCSS('filter', 'brightness(0.86)');
  await page.mouse.up();
});
