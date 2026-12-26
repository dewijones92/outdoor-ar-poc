import { expect, test, type Page } from '@playwright/test';
import {
  changeWorld,
  endSessionFromOutside,
  fakeXrFacts,
  findTheGround,
  installFakeXr,
  startSpaceAgainAt,
  startWalking,
  type FakeWorld,
} from './fakeXr';
import {
  createScene,
  downloadedBytes,
  holdPhoneUpright,
  logBrowser,
  loseAndRestoreGraphics,
  paintedPixels,
  placeCube,
  setHidden,
  shot,
  startAr,
  turnPhoneTo,
  unzip,
  waitForNoticesToGo,
} from './phone';
import { openPictureSheet, sceneRow } from './pictures';

const HERE = { latitude: 52.34567, longitude: -4.76543, accuracy: 4 };
const ONE_STEP_AWAY = { latitude: 52.34568, longitude: -4.76544, accuracy: 4 };
const WIDTH = 412;
const MIDDLE = WIDTH / 2;
const ACROSS_THE_CUBE = 0.66;

type OtherAppsWindow = Window & { openedOtherApps?: string[] };

test.use({ viewport: { width: WIDTH, height: 915 }, geolocation: HERE });

test.beforeEach(({ page }) => logBrowser(page));

async function openWalkable(page: Page, world: Partial<FakeWorld> = {}): Promise<void> {
  await installFakeXr(page, world);
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await expect(page.locator('#walk-start')).toBeVisible();
}

async function walkWithACube(page: Page): Promise<void> {
  await createScene(page, 'Walk');
  await startWalking(page);
  await findTheGround(page);
  await placeCube(page);
  await page.locator('[data-action="clear-selection"]').click();
}

async function cubeOnScreen(page: Page): Promise<{ middle: number; width: number }> {
  const row = await sceneRow(page, ACROSS_THE_CUBE);
  const columns = row.flatMap(([, , , alpha], column) => (alpha > 128 ? [column] : []));
  if (columns.length === 0) return { middle: Number.NaN, width: 0 };
  const first = columns[0];
  const last = columns[columns.length - 1];
  return { middle: (first + last) / 2, width: last - first + 1 };
}

async function expectCubeAt(page: Page, wanted: number, tolerance: number): Promise<void> {
  const farOff = async () => Math.abs((await cubeOnScreen(page)).middle - wanted);
  await expect.poll(farOff, { message: `the cube is about ${wanted} pixels from the left` }).toBeLessThan(tolerance);
}

async function expectLookingAround(page: Page): Promise<void> {
  await expect(page.locator('#walk-start')).toBeVisible();
  await expect(page.locator('#walk-stop')).toBeHidden();
  await expect(page.locator('#lens-button')).toBeVisible();
  const cameraWidth = () => page.locator('#camera').evaluate((video) => (video as HTMLVideoElement).videoWidth);
  await expect.poll(cameraWidth, { message: 'the camera is back' }).toBeGreaterThan(0);
  expect((await fakeXrFacts(page)).sessionsOpen).toBe(0);
}

test('Walk around is hidden where the browser does not offer it', async ({ page }) => {
  await page.goto('./');
  await holdPhoneUpright(page);
  await Promise.all([
    page.waitForEvent('console', (message) => message.text().includes('[walk] offered=false')),
    startAr(page),
  ]);

  await expect(page.locator('#walk-start')).toBeHidden();
  await expect(page.locator('#walk-row')).toBeHidden();
});

test('Walk around is offered in the camera view where the browser has it', async ({ page }) => {
  await openWalkable(page);

  await expect(page.locator('#start-mode')).toContainText('tap Walk around in the camera view');
  await expect(page.locator('#walk-start')).toHaveText('Walk around');
  await expect(page.locator('[data-capability="walk-around-ar"]')).toHaveCount(0);
  await waitForNoticesToGo(page);
  await shot(page, '24-walk-around-button');
});

test('an object stays where it is while the person walks past it and up to it', async ({ page }) => {
  await openWalkable(page);
  await createScene(page, 'Walk');
  await startWalking(page);
  await expect(page.locator('#lens-button')).toBeHidden();
  await shot(page, '25-finding-the-ground');
  await findTheGround(page);
  await expect(page.locator('#walk-real-things'), 'this phone cannot measure real things').toBeHidden();
  await placeCube(page);
  await page.locator('[data-action="clear-selection"]').click();
  await expectCubeAt(page, MIDDLE, 5);
  const fromAfar = await cubeOnScreen(page);
  await shot(page, '26-object-straight-ahead');

  await changeWorld(page, { x: 0.8 });
  await expectCubeAt(page, MIDDLE - 111, 20);
  await shot(page, '27-same-object-after-a-step-right');

  await changeWorld(page, { x: 0, z: -2.7 });
  await expectCubeAt(page, MIDDLE, 5);
  expect((await cubeOnScreen(page)).width).toBeGreaterThan(fromAfar.width * 1.6);

  await changeWorld(page, { x: 0, z: -12, yaw: 180 });
  await expectCubeAt(page, MIDDLE, 5);
  const { requests, cameraOnWhenGranted } = await fakeXrFacts(page);
  expect(requests).toEqual([['local', 'hit-test', 'dom-overlay']]);
  expect(cameraOnWhenGranted, 'the camera is let go before the session starts').toEqual([false]);
});

test('a real thing hides an object behind it, and one further away does not', async ({ page }) => {
  await openWalkable(page, { realThings: { left: 8, right: 8 } });
  await page.addStyleTag({
    content: 'html.is-walking { background: linear-gradient(to right, #a0694b 50%, #cfe0ee 50%) !important }',
  });
  await walkWithACube(page);
  const control = page.locator('#walk-real-things');
  await expect(control).toHaveText('Hide behind real things: on');
  await expectCubeAt(page, MIDDLE, 5);
  const { width } = await cubeOnScreen(page);
  expect(width, 'a wall behind the cube hides nothing').toBeGreaterThan(80);
  const widthNow = async () => (await cubeOnScreen(page)).width;

  await changeWorld(page, { realThings: { left: 2, right: 8 } });
  await expectCubeAt(page, MIDDLE + width / 4, 8);
  await expect.poll(async () => Math.abs((await widthNow()) - width / 2)).toBeLessThan(12);
  await shot(page, '34-half-behind-a-real-wall');

  await changeWorld(page, { realThings: { left: 2, right: 2 } });
  await expect.poll(() => paintedPixels(page), { message: 'the whole cube is behind the wall' }).toBe(0);

  await control.click();
  await expect(control).toHaveText('Hide behind real things: off');
  await expect.poll(widthNow).toBe(width);
  await control.click();
  await expect.poll(widthNow).toBe(0);

  await changeWorld(page, { realThings: { left: 0, right: 0 } });
  await expect.poll(widthNow, { message: 'what was not measured hides nothing' }).toBe(width);
  await changeWorld(page, { realThings: { left: 5.2, right: 5.2 } });
  await page.waitForTimeout(300);
  expect(await widthNow(), 'ground as near as the cube hides nothing').toBe(width);
});

test('nothing is placed before the ground is found, or by a tap on a button', async ({ page }) => {
  await openWalkable(page, { pausesPage: true });
  await createScene(page, 'Walk');
  await startWalking(page);
  await page.locator('[data-action="show-assets"]').click();
  await page.locator('#assets-dialog').getByRole('button', { name: 'Meter Cube' }).click();

  await page.mouse.click(MIDDLE, 640);
  await expect(page.locator('#walk-message')).toContainText('Nothing was placed');
  await expect(page.locator('#toolbar-selected')).toBeHidden();

  await changeWorld(page, { pitch: -45 });
  await expect(page.locator('#walk-message')).toContainText('The ground is found');
  await changeWorld(page, { pitch: 0 });
  await page.locator('#walk-ground-again').click();
  await expect(page.locator('#walk-message')).toHaveText('Move the phone slowly and point it at the ground.');
  await changeWorld(page, { pitch: -45 });
  await expect(page.locator('#walk-message')).toContainText('The ground is found');
  await expect(page.locator('#toolbar-selected')).toBeHidden();
  expect((await fakeXrFacts(page)).selects, 'no tap is handled twice').toBe(0);

  await page.mouse.click(MIDDLE, 457);
  await expect(page.locator('#selected-name')).toHaveText('Meter Cube');
  await page.locator('#walk-stop').click();
  await expectLookingAround(page);
});

test('every sheet can be reached and used while walking', async ({ page }) => {
  await openWalkable(page);
  await waitForNoticesToGo(page);
  await startWalking(page);

  await openPictureSheet(page);
  await page.locator('#sphere-built-in').getByRole('button', { name: 'Garden Sample 360' }).click();
  await expect(page.locator('#sphere-bar')).toBeVisible();
  await page.locator('[data-action="close-sphere-controls"]').click();

  await page.locator('.hud [data-record="record-menu"]').click();
  await page.locator('[data-record="record-last-minute"]').click();
  await expect(page.locator('#capture-size')).toContainText('KB');
  await page.locator('#capture-dialog [data-close]').click();
  await expect(page.locator('#capture-dialog')).toBeHidden();

  await createScene(page, 'Made while walking');
  await findTheGround(page);
  await page.locator('[data-action="show-assets"]').click();
  await page.locator('#assets-dialog').getByRole('button', { name: 'Meter Cube' }).click();
  await expect(page.locator('#assets-dialog')).toBeHidden();
  await page.mouse.click(MIDDLE, 640);
  await expect(page.locator('#selected-name')).toHaveText('Meter Cube');
  await page.locator('[data-action="clear-selection"]').click();

  await page.locator('[data-action="close-scene"]').click();
  await page.locator('[data-action="show-scenes"]').click();
  const list = page.locator('#scene-list');
  await list.getByRole('button', { name: 'Rename' }).click();
  await page.locator('#rename-name').fill('Renamed while walking');
  await page.locator('#rename-dialog button[value="yes"]').click();
  await expect(list).toContainText('Renamed while walking');
  await list.getByRole('button', { name: 'Delete' }).click();
  await page.locator('#delete-dialog button[value="yes"]').click();
  await expect(page.locator('#scene-list-empty')).toBeVisible();
  await page.locator('#scenes-dialog [data-close]').click();

  await expect(page.locator('#walk-stop')).toBeVisible();
  expect((await fakeXrFacts(page)).sessionsOpen).toBe(1);
});

test('losing track keeps drawing, follows the gyro and comes back without a jump', async ({ page }) => {
  await openWalkable(page);
  await walkWithACube(page);
  await expectCubeAt(page, MIDDLE, 5);

  await changeWorld(page, { isTracked: false });
  await expect(page.locator('#walk-message')).toContainText('The phone has lost its place');
  await expectCubeAt(page, MIDDLE, 5);
  await turnPhoneTo(page, 10);
  await expectCubeAt(page, MIDDLE + 124, 30);
  await shot(page, '28-tracking-lost');
  const { middle } = await cubeOnScreen(page);

  await changeWorld(page, { isTracked: true, yaw: -10 });
  await expect(page.locator('#walk-message')).toContainText('The ground is found');
  await expectCubeAt(page, middle, 6);

  await changeWorld(page, { isPlaceGuessed: true, x: 3 });
  await expect(page.locator('#walk-message')).toContainText('The phone has lost its place');
  await expectCubeAt(page, middle, 6);
});

test('when the phone starts its own space again the object stays and the ground is found again', async ({ page }) => {
  await openWalkable(page);
  await walkWithACube(page);
  await startSpaceAgainAt(page, { x: 40, z: 25, yaw: 70 });

  await expect(page.locator('#walk-message')).toContainText('point it at the ground');
  await expectCubeAt(page, MIDDLE, 5);
  await findTheGround(page);
  await expectCubeAt(page, MIDDLE, 5);
});

test('a session ended by the phone returns to looking around with the camera on', async ({ page }) => {
  await openWalkable(page);
  await walkWithACube(page);

  await endSessionFromOutside(page);

  await expect(page.locator('#walk-message')).toContainText('Walk-around AR has stopped');
  await expectLookingAround(page);
  await expect(page.locator('html')).not.toHaveClass(/is-walking/);
  await expectCubeAt(page, MIDDLE, 5);
  await shot(page, '29-back-in-look-around');

  await startWalking(page);
  await page.locator('#walk-stop').click();
  await expectLookingAround(page);
  await expect(page.locator('#walk-message')).toHaveText('');
});

test('a refusal says why and gives the camera back', async ({ page }) => {
  await openWalkable(page, { refusal: 'NotSupportedError' });

  await page.locator('#walk-start').click();

  await expect(page.locator('#walk-message')).toContainText('Google Play Services for AR is up to date');
  await expectLookingAround(page);
  await changeWorld(page, { refusal: null });
  await startWalking(page);
});

test('stopping or hiding the app before the phone has answered is safe', async ({ page }) => {
  await openWalkable(page, { answerAfterMs: 600 });

  await page.locator('#walk-start').click();
  await expect(page.locator('#walk-message')).toContainText('Starting walk-around AR');
  await page.locator('#walk-stop').click();
  await expectLookingAround(page);

  await page.locator('#walk-start').click();
  await setHidden(page, true);
  await page.waitForTimeout(1_000);
  expect((await fakeXrFacts(page)).sessionsOpen).toBe(0);
  await setHidden(page, false);
  await expectLookingAround(page);
  await expect(page.locator('#walk-message')).toContainText('Walk-around AR has stopped');
});

test('objects are still drawn when the graphics start again before or during walk-around', async ({ page }) => {
  await openWalkable(page, { restartsGraphics: true });
  await createScene(page, 'Walk');
  await placeCube(page);

  await startWalking(page);

  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(500);

  await loseAndRestoreGraphics(page);
  await expect(page.locator('#walk-message')).toContainText('Walk-around AR has stopped');
  await expectLookingAround(page);
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(500);
});

test('sharing or choosing a picture leaves walk-around first', async ({ page }) => {
  await page.addInitScript(() => {
    const seen = window as OtherAppsWindow;
    seen.openedOtherApps = [];
    const note = (what: string) => {
      const { fakeXr } = window as Window & { fakeXr?: { sessionsOpen: number } };
      seen.openedOtherApps?.push(`${what} with ${fakeXr?.sessionsOpen} sessions open`);
    };
    Object.defineProperty(navigator, 'canShare', { value: () => true });
    Object.defineProperty(navigator, 'share', { value: async () => note('share') });
    const click = HTMLInputElement.prototype.click;
    HTMLInputElement.prototype.click = function clickAndNote(this: HTMLInputElement) {
      if (this.type === 'file') note('choose');
      click.call(this);
    };
  });
  await openWalkable(page);
  await waitForNoticesToGo(page);
  await startWalking(page);
  await page.locator('.hud [data-record="record-menu"]').click();
  await page.locator('[data-record="record-last-minute"]').click();
  await page.locator('[data-record="capture-share"]').click();
  await expect(page.locator('#capture-status')).toContainText('Shared.');
  const openedOtherApps = () => page.evaluate(() => (window as OtherAppsWindow).openedOtherApps);
  expect(await openedOtherApps()).toEqual(['share with 0 sessions open']);
  await expect(page.locator('#walk-message')).toContainText("can't show anything else on top of it");
  await page.locator('#capture-dialog [data-close]').click();
  await expectLookingAround(page);

  await startWalking(page);
  await openPictureSheet(page);
  await Promise.all([
    page.waitForEvent('filechooser'),
    page.locator('[data-action="choose-sphere-file"]').click(),
  ]);
  expect(await openedOtherApps()).toEqual(['share with 0 sessions open', 'choose with 0 sessions open']);
});

test('saving a spot leaves walk-around first when the phone would ask about location', async ({ page }) => {
  await page.addInitScript(() => {
    const ask = navigator.permissions.query.bind(navigator.permissions);
    navigator.permissions.query = async (wanted) =>
      wanted.name === 'geolocation' ? ({ state: 'prompt' } as PermissionStatus) : ask(wanted);
  });
  await openWalkable(page);
  await walkWithACube(page);

  await page.locator('#save-spot-button').click();

  await expectLookingAround(page);
  await expect(page.locator('#scene-status')).toContainText('Saving this spot');
});

test('a recording goes on across the switch, with the walk in it but never where it was', async ({ page, context }) => {
  test.setTimeout(120_000);
  const videoStarted = (name: string) =>
    page.waitForEvent('console', (message) => message.text().includes(`camera video started name=${name} `));
  await installFakeXr(page);
  await page.goto('./');
  await holdPhoneUpright(page);
  await page.getByRole('button', { name: 'Record a problem' }).click();
  await page.locator('#record-video').check();
  await page.locator('[data-record="record-start"]').click();
  await Promise.all([videoStarted('camera.webm'), startAr(page)]);
  await page.waitForTimeout(3_000);

  await startWalking(page);
  await expect(page.locator('#walk-video')).toHaveText("The camera's picture is not recorded while you walk around.");
  await expect(page.locator('#walk-video')).toBeVisible();
  await findTheGround(page);
  await createScene(page, 'Hidden name');
  await page.waitForTimeout(1_200);
  await context.setGeolocation(ONE_STEP_AWAY);
  await expect(page.locator('#scene-status')).toContainText('Spot saved', { timeout: 30_000 });
  await changeWorld(page, { x: 1.5, z: -2 });
  await page.waitForTimeout(2_200);
  await Promise.all([videoStarted('camera-2.webm'), page.locator('#walk-stop').click()]);
  await page.waitForTimeout(3_000);
  await page.locator('[data-record="record-stop"]').click();
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.locator('[data-record="capture-save"]').click(),
  ]);

  const files = unzip(await downloadedBytes(download));
  const events = files.get('events.jsonl') ?? '';
  for (const line of [
    'phase=starting',
    'phase=walking ground_height_m=-1.40',
    'right_m=1.50',
    'ahead_m=2.00',
    'phase=off',
    'is not recorded while you walk around',
  ]) {
    expect(events, `The events say ${line}`).toContain(line);
  }
  expect(files.get('telemetry.csv')).toContain('web_walk_around');
  expect(JSON.parse(files.get('capture_metadata.json') ?? '')).toMatchObject({
    mode: 'pure_3dof_and_web_walk_around',
    cameraVideo: 'camera.webm, camera-2.webm',
  });
  const everything = [...files.values()].join('\n');
  for (const secret of ['52.345', '-4.765', '"latitude"', '"longitude"', 'Hidden name']) {
    expect(everything, `The file must not contain ${secret}`).not.toContain(secret);
  }
});

test('the walk-around controls fit a phone 360 pixels wide', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 });
  await openWalkable(page);
  await walkWithACube(page);

  for (const id of ['#walk-stop', '#walk-ground-again', '#walk-message']) {
    const box = await page.locator(id).boundingBox();
    expect(box && box.x >= 0 && box.x + box.width <= 360, `${id} is on the screen`).toBe(true);
  }
  expect((await page.locator('.hud').boundingBox())?.height).toBeLessThan(280);
  await shot(page, '30-walking-on-a-narrow-phone');
});
