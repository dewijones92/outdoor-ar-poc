import { expect, test, type BrowserContext, type Page } from '@playwright/test';
import { expectLikeApproved } from './approvedPictures';
import { findTheGround, installFakeXr, startWalking } from './fakeXr';
import {
  createScene,
  holdPhoneUpright,
  logBrowser,
  paintedPixels,
  placeObject,
  pretendItIs,
  saveSpot,
  startAr,
  waitForNoticesToGo,
} from './phone';
import { FOUR_SIDES, FRONT, expectMiddleOfScreen, openPictureSheet, showPicture } from './pictures';

const HERE = { latitude: 52.34567, longitude: -4.76543, accuracy: 4 };
const ONE_STEP_AWAY = { latitude: 52.34568, longitude: -4.76544, accuracy: 4 };
const SCENE = 'Picture scene';
const SUNNY_AFTERNOON = '2025-06-21T15:00:00Z';

test.use({ geolocation: HERE });

test.beforeEach(async ({ page }) => {
  logBrowser(page);
  await pretendItIs(page, SUNNY_AFTERNOON);
});

async function openAr(page: Page): Promise<void> {
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
}

async function openScene(page: Page, context: BrowserContext): Promise<void> {
  await openAr(page);
  await createScene(page, SCENE);
  await saveSpot(page, context, ONE_STEP_AWAY);
}

async function openSceneWithObjects(page: Page, context: BrowserContext): Promise<void> {
  await openScene(page, context);
  await placeObject(page, 'Meter Cube', 0.5, 0.7);
  await placeObject(page, 'Stone Cairn', 0.2, 0.68);
  await placeObject(page, 'Traffic Cone', 0.8, 0.72);
  await page.locator('[data-action="clear-selection"]').click();
  await expect(page.locator('#toolbar-selected')).toBeHidden();
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(1_000);
}

test('the start page looks as approved', async ({ page }) => {
  await page.goto('./');
  await expect(page.locator('#start-mode')).toContainText("'look around' mode");
  await expectLikeApproved(page, 'start');
});

test('looking around with objects looks as approved', async ({ page, context }) => {
  await openSceneWithObjects(page, context);
  await expectLikeApproved(page, 'look-around');
});

test('a 360 picture behind the controls looks as approved', async ({ page }) => {
  await openAr(page);
  await waitForNoticesToGo(page);
  await showPicture(page, FOUR_SIDES, 60);
  await expectMiddleOfScreen(page, [FRONT[0], FRONT[1], FRONT[2], 153]);
  await expectLikeApproved(page, '360-picture');
});

test('walking around an object looks as approved', async ({ page, context }) => {
  await installFakeXr(page);
  await openAr(page);
  await startWalking(page);
  await findTheGround(page);
  await createScene(page, SCENE);
  await saveSpot(page, context, ONE_STEP_AWAY);
  await placeObject(page, 'Meter Cube', 0.5, 0.7);
  await page.locator('[data-action="clear-selection"]').click();
  await expect(page.locator('#toolbar-selected')).toBeHidden();
  await expect.poll(() => paintedPixels(page)).toBeGreaterThan(1_000);
  await expectLikeApproved(page, 'walk-around');
});

test('the list of scenes looks as approved', async ({ page, context }) => {
  await openSceneWithObjects(page, context);
  await page.locator('[data-action="close-scene"]').click();
  await page.locator('[data-action="show-scenes"]').click();
  await expect(page.locator('#scene-list')).toContainText(SCENE);
  await expectLikeApproved(page, 'scenes-sheet');
});

test('the list of objects looks as approved', async ({ page, context }) => {
  await openScene(page, context);
  await page.locator('[data-action="show-assets"]').click();
  await expect(page.locator('#asset-groups img').first()).toBeVisible({ timeout: 20_000 });
  await expect(page.locator('#asset-groups img[hidden]')).toHaveCount(0, { timeout: 20_000 });
  await expectLikeApproved(page, 'objects-sheet');
});

test('the choice of 360 pictures looks as approved', async ({ page }) => {
  await openAr(page);
  await openPictureSheet(page);
  await expectLikeApproved(page, '360-picture-sheet');
});

test('the sheet to record a problem looks as approved', async ({ page }) => {
  await page.goto('./');
  await page.getByRole('button', { name: 'Record a problem' }).click();
  await expect(page.locator('#record-contents li')).toHaveCount(4);
  await expectLikeApproved(page, 'record-sheet');
});
