import { expect, test } from '@playwright/test';
import { expectLikeApproved } from './approvedPictures';
import { pretendToBeAWholePhone } from './fake8thWall';
import { logBrowser, startAr, waitForNoticesToGo } from './phone';
import { FOUR_SIDES, FRONT, expectMiddleOfScreen, showPicture } from './pictures';

test.beforeEach(({ page }) => logBrowser(page));

test('Safari engine: the start page looks as approved', async ({ page }) => {
  await page.goto('./');
  await expect(page.locator('#start-mode')).toContainText("'look around' mode");
  await expect(page.locator('#install-text')).toContainText('Add to Home Screen');
  await expect(page.locator('#start [data-walk-experiment]')).toHaveText('Try walking around');
  await expectLikeApproved(page, 'start');
});

test('Safari engine: a 360 picture behind the controls looks as approved', async ({ page }) => {
  await page.goto('./');
  await startAr(page);
  await waitForNoticesToGo(page);
  await showPicture(page, FOUR_SIDES);
  await expectMiddleOfScreen(page, FRONT);
  await expectLikeApproved(page, '360-picture');
});

test('Safari engine: the sheet to record a problem looks as approved', async ({ page }) => {
  await page.goto('./');
  await page.getByRole('button', { name: 'Record a problem' }).click();
  await expect(page.locator('#record-contents li')).toHaveCount(4);
  await expectLikeApproved(page, 'record-sheet');
});

test('Safari engine: the sheet of the walk-around experiment looks as approved', async ({ page }) => {
  await pretendToBeAWholePhone(page);
  await page.goto('./');
  await page.locator('#start [data-walk-experiment]').click();
  await expect(page.locator('#walk-experiment-notice')).toContainText('Niantic Spatial');
  await expectLikeApproved(page, 'walk-experiment-sheet');
});
