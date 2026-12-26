import { expect, test, type APIRequestContext, type BrowserContext, type Page } from '@playwright/test';
import { filesMissingOffline, leaveApp, waitForOfflineCopy } from './offline';
import {
  createScene,
  downloadedBytes,
  holdPhoneUpright,
  logBrowser,
  matchTheCameraByHand,
  openSavedScene,
  paintedPixels,
  placeObject,
  saveSpot,
  shot,
  startAr,
  turnPhoneTo,
  unzip,
  waitForNoticesToGo,
} from './phone';
import { FOUR_SIDES, FRONT, expectMiddleOfScreen, openPictureSheet, showPicture } from './pictures';

const HERE = { latitude: 52.34567, longitude: -4.76543, accuracy: 4 };
const ONE_STEP_AWAY = { latitude: 52.34568, longitude: -4.76544, accuracy: 4 };
const PORTRAIT = { width: 412, height: 915 };
const LANDSCAPE = { width: 915, height: 412 };
const SCENE = 'Kept through an update';
const OPACITY = 40;
const LENS = 70;
const MOST_VISITS = 3;

test.use({ viewport: PORTRAIT, geolocation: HERE });

test.beforeEach(({ page }) => logBrowser(page));

async function publish(request: APIRequestContext, version: 'before' | 'now'): Promise<string> {
  const answer = await request.post(`/serve?version=${version}`);
  expect(answer.ok(), await answer.text()).toBe(true);
  const html = await (await request.get('/')).text();
  const script = /<script[^>]+type="module"[^>]+src="([^"]+)"/.exec(html)?.[1];
  if (!script) throw new Error(`The start page of version ${version} loads no script`);
  return script;
}

function runningScript(page: Page): Promise<string | null> {
  return page.locator('script[type="module"][src]').first().getAttribute('src');
}

async function hasWaitingVersion(page: Page): Promise<boolean> {
  return page.evaluate(async () => (await navigator.serviceWorker.getRegistration())?.waiting != null);
}

async function openUntilRunning(page: Page, script: string): Promise<void> {
  for (let visit = 1; visit <= MOST_VISITS; visit++) {
    await page.goto('./');
    if ((await runningScript(page)) === script) {
      console.log(`dewidebug [update] took over on visit=${visit}`);
      return;
    }
    await expect(async () => {
      const isReady = (await runningScript(page)) === script || (await hasWaitingVersion(page));
      expect(isReady, 'the browser has fetched the published version').toBe(true);
    }).toPass({ timeout: 60_000 });
    await leaveApp(page);
  }
  throw new Error(`After ${MOST_VISITS} visits the published version still does not run`);
}

async function offerInstall(page: Page): Promise<void> {
  await page.evaluate(() => {
    const offer = new Event('beforeinstallprompt', { cancelable: true });
    window.dispatchEvent(Object.assign(offer, { prompt: () => Promise.resolve() }));
  });
}

async function useEverything(page: Page, context: BrowserContext): Promise<void> {
  await offerInstall(page);
  await page.locator('#install-dismiss').click();
  await expect(page.locator('#install')).toBeHidden();

  await holdPhoneUpright(page);
  await startAr(page);
  await createScene(page, SCENE);
  await saveSpot(page, context, ONE_STEP_AWAY);
  await placeObject(page, 'Meter Cube');
  await placeObject(page, 'Cat', 0.25, 0.75);
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(500);

  await page.setViewportSize(LANDSCAPE);
  await page.locator('[data-action="show-lens"]').click();
  await page.locator('[data-action="start-lens"]').click();
  await matchTheCameraByHand(page, LENS);
  await turnPhoneTo(page, 0);
  await page.setViewportSize(PORTRAIT);

  const kept = page.waitForEvent('console', (message) => message.text().includes('picture kept on this phone=true'));
  await showPicture(page, FOUR_SIDES, OPACITY);
  await kept;
  await page.locator('[data-action="close-sphere-controls"]').click();

  await page.locator('.hud [data-record="record-menu"]').click();
  await page.locator('[data-record="record-start"]').click();
  await page.waitForTimeout(3_000);
  await page.locator('[data-record="record-stop"]').click();
  await expect(page.locator('#capture-size')).toContainText('.zip');
  await page.locator('#capture-dialog [data-close]').click();
  await page.waitForTimeout(1_000);
}

async function expectRecordingKept(page: Page): Promise<void> {
  await expect(page.locator('#unfinished-dialog')).toBeVisible();
  await page.locator('[data-record="unfinished-keep"]').click();
  await expect(page.locator('#capture-size')).toContainText('.zip');
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.locator('[data-record="capture-save"]').click(),
  ]);
  const files = unzip(await downloadedBytes(download));
  expect(JSON.parse(files.get('sensor_trace.json') ?? '').frames.length).toBeGreaterThan(10);
  expect(files.get('motion.csv')?.split('\n').length).toBeGreaterThan(10);
  await page.locator('[data-record="capture-delete"]').click();
  await expect(page.locator('#capture-dialog')).toBeHidden();
}

async function startWithTheKeptLens(page: Page): Promise<void> {
  await offerInstall(page);
  await expect(page.locator('#install'), 'the install card stays away').toBeHidden();
  await holdPhoneUpright(page);
  const nearlyTheSame = new RegExp(`\\[lens\\] degrees=(${LENS - 1}|${LENS})(\\D|$)`);
  await Promise.all([
    page.waitForEvent('console', (message) => nearlyTheSame.test(message.text())),
    startAr(page),
  ]);
  await waitForNoticesToGo(page);
  await page.locator('[data-action="show-lens"]').click();
  await expect(page.locator('#lens-reset')).toBeVisible();
  await page.locator('#lens-dialog [data-close]').click();
}

async function expectPictureKept(page: Page): Promise<void> {
  await openPictureSheet(page);
  await page.locator('[data-action="show-kept-sphere"]').click();
  await expect(page.locator('#sphere-opacity-text')).toHaveText(`${OPACITY}%`);
  await expectMiddleOfScreen(page, [FRONT[0], FRONT[1], FRONT[2], Math.round(OPACITY * 2.55)]);
  await page.locator('[data-action="close-sphere-controls"]').click();
}

test('an update loses nothing that people made with the version before', async ({ page, context, request }) => {
  test.setTimeout(300_000);
  const before = await publish(request, 'before');
  await page.goto('./');
  await waitForOfflineCopy(page);
  expect(await runningScript(page), 'the earlier version runs first').toBe(before);
  await useEverything(page, context);
  await shot(page, '40-before-the-update');
  await leaveApp(page);

  const now = await publish(request, 'now');
  expect(now, 'the two versions are different builds').not.toBe(before);
  await openUntilRunning(page, now);
  expect(await filesMissingOffline(page), 'files missing from the new offline copy').toEqual([]);
  await expectRecordingKept(page);
  await startWithTheKeptLens(page);
  await openSavedScene(page, context, { name: SCENE, objects: 2 }, HERE);
  await placeObject(page, 'Meter Cube', 0.75, 0.75);
  await expectPictureKept(page);
  await shot(page, '41-after-the-update');
  await leaveApp(page);

  await context.setOffline(true);
  await page.goto('./');
  expect(await runningScript(page), 'the new version also opens without internet').toBe(now);
  await startWithTheKeptLens(page);
  await openSavedScene(page, context, { name: SCENE, objects: 3 }, ONE_STEP_AWAY);
  await expectPictureKept(page);
  await shot(page, '42-after-the-update-without-internet');
});

test('this version makes way for the one that comes after it', async ({ page, request }) => {
  test.setTimeout(180_000);
  const now = await publish(request, 'now');
  await page.goto('./');
  await waitForOfflineCopy(page);
  expect(await runningScript(page)).toBe(now);
  await leaveApp(page);

  const other = await publish(request, 'before');
  await openUntilRunning(page, other);
});
