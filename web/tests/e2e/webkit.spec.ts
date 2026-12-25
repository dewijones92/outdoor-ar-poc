import { expect, test } from '@playwright/test';
import { downloadedBytes, logBrowser, shot, startAr, unzip } from './phone';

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
