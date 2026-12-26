import { devices, expect, test, type Page } from '@playwright/test';
import {
  breakTheEngine,
  changeEngineWorld,
  engineFacts,
  engineRequests,
  findTheEnginesGround,
  installFake8thWall,
  keptEngineCaches,
  serveTheFake,
  startWalkingWithTheEngine,
  turnExperiment,
  type EngineWorld,
} from './fake8thWall';
import { installFakeXr } from './fakeXr';
import {
  createScene,
  downloadedBytes,
  holdPhoneUpright,
  logBrowser,
  loseAndRestoreGraphics,
  placeCube,
  setHidden,
  shot,
  startAr,
  unzip,
  waitForNoticesToGo,
} from './phone';
import { cubeOnScreen, expectCubeAt } from './pictures';

const WIDTH = 412;
const MIDDLE = WIDTH / 2;
const ENGINE_FILES = '**/engine/8thwall-*/*.js';

// The service worker would fetch the engine's files past the stand-in.
test.use({
  viewport: { width: WIDTH, height: 915 },
  userAgent: devices['iPhone 13'].userAgent,
  hasTouch: true,
  serviceWorkers: 'block',
});

test.beforeEach(({ page }) => logBrowser(page));

async function openOnAnIphone(page: Page, world: Partial<EngineWorld> = {}): Promise<void> {
  await installFake8thWall(page, world);
  await page.goto('./');
  await holdPhoneUpright(page);
  await expect(page.locator('#start [data-walk-experiment]')).toBeVisible();
}

async function openWithTheExperimentOn(page: Page, world: Partial<EngineWorld> = {}): Promise<void> {
  await openOnAnIphone(page, world);
  await turnExperiment(page, true);
  await startAr(page);
  await expect(page.locator('#walk-start')).toBeVisible();
}

async function walkWithACube(page: Page): Promise<void> {
  await createScene(page, 'Garden');
  await startWalkingWithTheEngine(page);
  await findTheEnginesGround(page);
  await placeCube(page);
  await page.locator('[data-action="clear-selection"]').click();
  await expectCubeAt(page, MIDDLE, 5);
}

async function expectLookingAround(page: Page): Promise<void> {
  await expect(page.locator('#walk-stop')).toBeHidden();
  await expect(page.locator('#lens-button')).toBeVisible();
  await expect(page.locator('.walk-camera')).toHaveCount(0);
  const cameraIsOn = () =>
    page.locator('#camera').evaluate((video) => {
      const stream = (video as HTMLVideoElement).srcObject;
      return stream instanceof MediaStream && stream.getVideoTracks()[0]?.readyState === 'live';
    });
  await expect.poll(cameraIsOn, { message: 'the look-around camera is on' }).toBe(true);
  const { isRunning, cameraIsOn: engineCameraIsOn } = await engineFacts(page);
  expect({ isRunning, engineCameraIsOn }).toEqual({ isRunning: false, engineCameraIsOn: false });
}

test('the experiment is off at first and nothing of the engine is downloaded or kept', async ({ page }) => {
  const requests = engineRequests(page);
  await openOnAnIphone(page);

  await expect(page.locator('#start-mode')).toContainText("'look around' mode");
  await expect(page.locator('#start [data-walk-experiment]')).toHaveText('Try walking around');
  await shot(page, '60-walk-experiment-offered');
  await startAr(page);
  await expect(page.locator('#walk-experiment-open')).toBeVisible();
  await expect(page.locator('#walk-start')).toBeHidden();
  await page.waitForTimeout(1_500);

  expect(requests).toEqual([]);
  expect(await keptEngineCaches(page)).toEqual([]);
  expect(await page.evaluate(() => localStorage.getItem('outdoor-ar.walk-experiment'))).toBeNull();
  expect(await page.evaluate(() => 'XR8' in window)).toBe(false);
});

test('the switch says what it does and who made the engine, and is remembered', async ({ page }) => {
  await openOnAnIphone(page);
  await page.locator('#start [data-walk-experiment]').click();
  const dialog = page.locator('#walk-experiment-dialog');

  for (const words of ['It is an experiment', 'wobble', 'about 7 MB', 'turn it off again']) {
    await expect(dialog).toContainText(words);
  }
  await expect(page.locator('#walk-experiment-notice')).toHaveText(
    'This product includes the XR Engine software developed by Niantic Spatial, Inc. ' +
      'Copyright © 2026 Niantic Spatial, Inc. All rights reserved.',
  );
  await expect(page.locator('#walk-experiment-terms')).toContainText('without any warranty');
  await expect(page.locator('#walk-experiment-licence')).toHaveAttribute(
    'href',
    'https://github.com/8thwall/engine/blob/main/LICENSE',
  );
  const toggle = page.getByRole('switch', { name: 'Walk around on this phone' });
  await expect(toggle).not.toBeChecked();
  expect((await dialog.locator('.tick').boundingBox())?.height).toBeGreaterThanOrEqual(44);
  await toggle.check();
  await shot(page, '61-walk-experiment-switch');
  await dialog.locator('[data-close]').click();
  await expect(page.locator('#start-mode')).toContainText('The walk-around experiment is on');

  await page.reload();
  await expect(page.locator('#start [data-walk-experiment]')).toHaveText('Experiment: on');
  await turnExperiment(page, false);
  await page.reload();
  await expect(page.locator('#start [data-walk-experiment]')).toHaveText('Try walking around');
});

test('a browser with walk-around AR of its own keeps it and never sees the switch', async ({ page }) => {
  await page.addInitScript(() => localStorage.setItem('outdoor-ar.walk-experiment', 'on'));
  const requests = engineRequests(page);
  await installFakeXr(page);
  await page.goto('./');
  await startAr(page);

  await expect(page.locator('#walk-start')).toBeVisible();
  await expect(page.locator('#walk-experiment-open')).toBeHidden();
  expect(requests).toEqual([]);
});

test('with the experiment on, an iPhone walks up to an object and it gets bigger', async ({ page }) => {
  await openWithTheExperimentOn(page);
  await walkWithACube(page);
  const fromAfar = await cubeOnScreen(page);
  await shot(page, '62-experiment-object-ahead');
  await expect(page.locator('#walk-real-things'), 'real things cannot hide objects here').toBeHidden();
  await expect(page.locator('#walk-start-again')).toBeVisible();

  await changeEngineWorld(page, { x: 0.8 });
  await expectCubeAt(page, MIDDLE - 111, 20);
  await changeEngineWorld(page, { x: 0, z: -2.7 });
  await expectCubeAt(page, MIDDLE, 5);
  expect((await cubeOnScreen(page)).width).toBeGreaterThan(fromAfar.width * 1.6);
  await shot(page, '63-experiment-object-close-by');

  const { appCameraOnAtRun, configured, chunks, startHeight } = await engineFacts(page);
  expect(appCameraOnAtRun, 'the look-around camera is let go before the engine opens it').toEqual([false]);
  expect(chunks).toEqual(['slam']);
  expect(configured).toEqual([
    { scale: 'absolute', leftHandedAxes: false, mirroredDisplay: false, disableWorldTracking: false },
  ]);
  expect(startHeight).toBeGreaterThan(0);

  await page.locator('#walk-stop').click();
  await expectLookingAround(page);
  await expect(page.locator('#walk-message')).toHaveText('');
  await startWalkingWithTheEngine(page);
  await page.locator('#walk-stop').click();
  await expectLookingAround(page);
});

test('losing track keeps drawing the object, and Start again looks for the ground anew', async ({ page }) => {
  await openWithTheExperimentOn(page);
  await walkWithACube(page);

  await changeEngineWorld(page, { status: 'LIMITED', x: 3 });
  await expect(page.locator('#walk-message')).toContainText('The phone has lost its place');
  await expectCubeAt(page, MIDDLE, 5);
  await shot(page, '64-experiment-lost-its-place');

  await page.locator('#walk-start-again').click();
  await expect(page.locator('#walk-message')).toHaveText('Move the phone slowly and point it at the ground.');
  await findTheEnginesGround(page);
  await expectCubeAt(page, MIDDLE, 5);
  expect((await engineFacts(page)).timesRecentred).toBe(1);
});

test('a failed download says so, keeps looking around, and Try again works', async ({ page }) => {
  await openWithTheExperimentOn(page);
  await page.unroute(ENGINE_FILES);
  await page.route(ENGINE_FILES, (route) => route.abort());

  await page.locator('#walk-start').click();

  await expect(page.locator('#walk-message')).toContainText("couldn't be downloaded");
  await expect(page.locator('#walk-start')).toHaveText('Try again');
  await expectLookingAround(page);
  await shot(page, '65-experiment-download-failed');
  await serveTheFake(page);
  await startWalkingWithTheEngine(page);
});

test('a slow download names the maker, leaves the camera on and can be stopped', async ({ page }) => {
  await openWithTheExperimentOn(page);
  await page.unroute(ENGINE_FILES);
  await page.route(ENGINE_FILES, () => {});

  await page.locator('#walk-start').click();

  await expect(page.locator('#walk-message')).toContainText('Getting the walk-around part: 0%');
  await expect(page.locator('#walk-message')).toContainText('Powered by 8th Wall.');
  await page.locator('#walk-stop').click();
  await expectLookingAround(page);
  await expect(page.locator('#walk-message')).toHaveText('');
});

test('a refused camera or refused motion sensors lead back to looking around', async ({ page }) => {
  await openWithTheExperimentOn(page, { camera: 'refused' });

  await page.locator('#walk-start').click();
  await expect(page.locator('#walk-message')).toContainText("couldn't open the camera");
  await expectLookingAround(page);

  await changeEngineWorld(page, { motion: 'denied' });
  await page.locator('#walk-start').click();
  await expect(page.locator('#walk-message')).toContainText('needs the motion sensors');
  await expectLookingAround(page);
});

test('turning the switch off while walking stops the engine and deletes its files', async ({ page }) => {
  await openWithTheExperimentOn(page);
  await walkWithACube(page);
  expect(await keptEngineCaches(page)).toHaveLength(1);

  await turnExperiment(page, false);

  await expectLookingAround(page);
  await expect(page.locator('#walk-start')).toBeHidden();
  await expect.poll(() => keptEngineCaches(page)).toEqual([]);
  expect(await page.evaluate(() => localStorage.getItem('outdoor-ar.walk-experiment'))).toBeNull();
});

test('hiding the app closes the engine and its camera at once', async ({ page }) => {
  await openWithTheExperimentOn(page);
  await walkWithACube(page);

  await setHidden(page, true);
  expect(await engineFacts(page)).toMatchObject({ isRunning: false, cameraIsOn: false });
  await setHidden(page, false);

  await expectLookingAround(page);
  await expect(page.locator('#walk-message')).toContainText('Walk-around AR has stopped');
});

test('an engine that breaks down, or loses the camera or the graphics, leads back to looking around', async ({
  page,
}) => {
  await openWithTheExperimentOn(page, { failsInRun: true });
  await page.locator('#walk-start').click();
  await expect(page.locator('#walk-message')).toContainText('Walk-around AR stopped working');
  await expectLookingAround(page);

  await changeEngineWorld(page, { failsInRun: false });
  await startWalkingWithTheEngine(page);
  await breakTheEngine(page, 'breakDown');
  await expect(page.locator('#walk-message')).toContainText('Walk-around AR stopped working');
  await expectLookingAround(page);

  await startWalkingWithTheEngine(page);
  await breakTheEngine(page, 'loseTheCamera');
  await expect(page.locator('#walk-message')).toContainText('Walk-around AR has stopped');
  await expectLookingAround(page);

  await startWalkingWithTheEngine(page);
  await loseAndRestoreGraphics(page);
  await expect(page.locator('#walk-message')).toContainText('Walk-around AR has stopped');
  await expectLookingAround(page);
});

test('a recording says which engine was used and how it tracked, but not where', async ({ page }) => {
  await openWithTheExperimentOn(page);
  await waitForNoticesToGo(page);
  await page.locator('.hud [data-record="record-menu"]').click();
  await page.locator('[data-record="record-start"]').click();
  await startWalkingWithTheEngine(page);
  await findTheEnginesGround(page);
  await page.waitForTimeout(1_200);
  await changeEngineWorld(page, { status: 'LIMITED' });
  await expect(page.locator('#walk-message')).toContainText('The phone has lost its place');
  await page.waitForTimeout(1_200);
  await page.locator('[data-record="record-stop"]').click();
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.locator('[data-record="capture-save"]').click(),
  ]);

  const files = unzip(await downloadedBytes(download));
  const events = files.get('events.jsonl') ?? '';
  for (const line of ['source=8th-wall', 'tracking=NORMAL', 'tracking=LIMITED', 'phase=walking ground_height_m=0.00']) {
    expect(events, `The events say ${line}`).toContain(line);
  }
  const metadata = files.get('capture_metadata.json') ?? '';
  expect(metadata).toContain('package 1.0.0, says stand-in');
  expect(files.get('telemetry.csv')).toContain('web_walk_around');
  expect([...files.values()].join('\n')).not.toMatch(/"latitude"|"longitude"/);
});

test('the experiment fits a phone 360 pixels wide', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 });
  await openWithTheExperimentOn(page);
  await startWalkingWithTheEngine(page);
  await findTheEnginesGround(page);

  for (const id of ['#walk-stop', '#walk-start-again', '#walk-experiment-open', '#walk-message']) {
    const box = await page.locator(id).boundingBox();
    expect(box && box.x >= 0 && box.x + box.width <= 360, `${id} is on the screen`).toBe(true);
  }
  expect((await page.locator('.hud').boundingBox())?.height).toBeLessThan(280);
  await shot(page, '66-experiment-on-a-narrow-phone');

  await page.locator('[data-action="take-photo"]').click();
  await expect(page.locator('#photo-advice')).toContainText('Take a screenshot');
  await expect(page.locator('#walk-stop')).toBeHidden({ timeout: 8_000 });
  await shot(page, '78-experiment-controls-hidden');
  await expect(page.locator('#walk-stop'), 'the controls come back').toBeVisible({ timeout: 10_000 });
});
