import { expect, test } from '@playwright/test';
import { filesMissingOffline, leaveApp, waitForOfflineCopy } from '../e2e/offline';
import {
  createScene,
  holdPhoneUpright,
  logBrowser,
  openSavedScene,
  paintedPixels,
  placeCube,
  saveSpot,
  shot,
  startAr,
} from '../e2e/phone';

const HERE = { latitude: 52.34567, longitude: -4.76543, accuracy: 4 };
const ONE_STEP_AWAY = { latitude: 52.34568, longitude: -4.76544, accuracy: 4 };
const SCENE = 'Live check';
const MINUTE = 60_000;
const PUBLISHING = 12 * MINUTE;

test.use({ geolocation: HERE });

test.beforeEach(({ page }) => logBrowser(page));

function releasedCommit(): string {
  return String(test.info().config.metadata.commit);
}

test('the published address serves the commit that was just released', async ({ request }) => {
  test.setTimeout(PUBLISHING + MINUTE);
  const commit = releasedCommit();
  await expect(async () => {
    const page = await request.get('./');
    expect(page.status(), 'the start page answers').toBe(200);
    const script = /<script[^>]+type="module"[^>]+src="([^"]+)"/.exec(await page.text())?.[1];
    if (!script) throw new Error('The start page loads no script');
    const code = await request.get(script);
    expect(code.status(), `the app's script ${script} answers`).toBe(200);
    const isReleased = (await code.text()).includes(commit);
    expect(isReleased, `the published site runs commit ${commit}, and not an older one`).toBe(true);
  }).toPass({ timeout: PUBLISHING, intervals: [10_000] });
});

test('the published site starts, keeps every file, places an object and works offline', async ({ page, context }) => {
  test.setTimeout(5 * MINUTE);
  await page.goto('./');
  await waitForOfflineCopy(page);
  expect(await filesMissingOffline(page), 'files missing from the offline copy').toEqual([]);

  await page.getByRole('button', { name: 'Record a problem' }).click();
  await page.locator('[data-record="record-last-minute"]').click();
  await expect(page.locator('#capture-size'), 'the commit in the name of a recording').toContainText(releasedCommit());
  await page.locator('[data-record="capture-delete"]').click();
  await expect(page.locator('#capture-dialog')).toBeHidden();

  await holdPhoneUpright(page);
  await startAr(page);
  await createScene(page, SCENE);
  await saveSpot(page, context, ONE_STEP_AWAY);
  await placeCube(page);
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(500);
  await shot(page, '50-live-site');
  await leaveApp(page);

  await context.setOffline(true);
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await openSavedScene(page, context, { name: SCENE, objects: 1 }, HERE);
  await shot(page, '51-live-site-without-internet');
});
