import { expect, test } from '@playwright/test';
import {
  changeEngineWorld,
  engineFacts,
  findTheEnginesGround,
  installFake8thWall,
  pretendToBeAWholePhone,
  startWalkingWithTheEngine,
  turnExperiment,
} from './fake8thWall';
import {
  createScene,
  downloadedBytes,
  logBrowser,
  placeCube,
  shot,
  startAr,
  unzip,
  waitForNoticesToGo,
} from './phone';
import {
  FOUR_SIDES,
  FRONT,
  cubeOnScreen,
  expectMiddleOfScreen,
  openPictureSheet,
  showPicture,
} from './pictures';

test.beforeEach(({ page }) => logBrowser(page));

test('Safari engine: the start page explains how to add the app to the home screen', async ({ page }) => {
  await page.goto('./');

  await expect(page.locator('#start-mode')).toContainText("'look around' mode");
  await expect(page.locator('#install-text')).toContainText('Add to Home Screen');
  await expect(page.locator('#install-button')).toBeHidden();
  await shot(page, '15-safari-engine-start');
  await page.locator('#install-dismiss').click();
  await expect(page.locator('#install')).toBeHidden();

  await page.reload();
  await expect(page.locator('#start-mode')).toContainText("'look around' mode");
  await expect(page.locator('#install')).toBeHidden();
});

test('Safari engine: without a camera the app starts, records, stops and saves', async ({ page }) => {
  await page.goto('./');
  await page.getByRole('button', { name: 'Record a problem' }).click();
  await page.locator('[data-record="record-start"]').click();
  await startAr(page);
  await expect(page.locator('#scene-name')).toHaveText('No scene open');
  await page.waitForTimeout(1_500);
  await page.locator('[data-record="record-stop"]').click();
  await expect(page.locator('#capture-dialog')).toBeVisible();
  await shot(page, '16-safari-engine-recording-ready');

  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.locator('[data-record="capture-save"]').click(),
  ]);

  const files = unzip(await downloadedBytes(download));
  expect([...files.keys()]).toContain('events.jsonl');
  expect(files.get('events.jsonl')).toContain('record-stop');
});

test('Safari engine: a chosen 360 picture shows, is offered after a reload and can be removed', async ({ page }) => {
  await page.goto('./');
  await startAr(page);
  const kept = page.waitForEvent('console', (message) => message.text().includes('picture kept on this phone=true'));
  await showPicture(page, FOUR_SIDES);
  await kept;
  await expectMiddleOfScreen(page, FRONT);
  await waitForNoticesToGo(page);
  await shot(page, '23-safari-engine-picture');

  await page.reload();
  await startAr(page);
  await openPictureSheet(page);
  await page.locator('[data-action="show-kept-sphere"]').click();
  await expectMiddleOfScreen(page, FRONT);
  await page.locator('[data-action="remove-sphere"]').click();
  await expectMiddleOfScreen(page, [0, 0, 0, 0]);
});

test.describe('the walk-around experiment', () => {
  test.use({ serviceWorkers: 'block' });

  test('Safari engine: with the experiment on, an object gets bigger when you walk up to it', async ({ page }) => {
    await pretendToBeAWholePhone(page);
    await installFake8thWall(page, { camera: 'none' });
    await page.goto('./');
    await turnExperiment(page, true);
    await startAr(page);
    await createScene(page, 'Garden');
    await waitForNoticesToGo(page);
    await startWalkingWithTheEngine(page);
    await findTheEnginesGround(page);
    await placeCube(page);
    await page.locator('[data-action="clear-selection"]').click();
    const fromAfar = await cubeOnScreen(page);
    expect(fromAfar.width).toBeGreaterThan(0);

    await changeEngineWorld(page, { z: -2.7 });

    await expect.poll(async () => (await cubeOnScreen(page)).width).toBeGreaterThan(fromAfar.width * 1.6);
    await shot(page, '67-safari-engine-walking');
    await page.locator('#walk-stop').click();
    await expect(page.locator('#walk-start')).toBeVisible();
    await expect(page.locator('.walk-camera')).toHaveCount(0);
    expect((await engineFacts(page)).isRunning).toBe(false);
  });

  test('Safari engine: the real 8th Wall engine loads and gets ready', async ({ page }) => {
    test.setTimeout(120_000);
    await pretendToBeAWholePhone(page);
    await page.goto('./');
    await turnExperiment(page, true);
    await startAr(page);
    await waitForNoticesToGo(page);
    const ready = page.waitForEvent('console', {
      predicate: (message) => message.text().includes('[walk] engine ready version='),
      timeout: 60_000,
    });

    await page.locator('#walk-start').click();

    await ready;
  });
});
