import { expect, test } from '@playwright/test';
import { downloadedBytes, logBrowser, shot, startAr, unzip, waitForNoticesToGo } from './phone';
import { turnInAMadeUpWorld } from './turningWorld';

test.use({ viewport: { width: 412, height: 915 } });

test.beforeEach(({ page }) => logBrowser(page));

test('turning the phone matches the app to its camera, and the phone remembers it', async ({ page }) => {
  test.setTimeout(120_000);
  await turnInAMadeUpWorld(page, { lensDegrees: 56, delayMs: 100 });
  await page.goto('./');
  await startAr(page);

  const remembered = () => page.evaluate(() => window.localStorage.getItem('outdoor-ar.camera-match') ?? '');
  await expect.poll(remembered, { timeout: 40_000 }).toContain('delay=');

  const found = /^v1 lens=([\d.]+) clock=SHOWN delay=([\d.]+)$/.exec(await remembered());
  expect(Math.abs(Number(found?.[1]) - 56), await remembered()).toBeLessThan(1.5);
  expect(Math.abs(Number(found?.[2]) - 100), await remembered()).toBeLessThan(15);

  await waitForNoticesToGo(page);
  await page.locator('[data-action="show-lens"]').click();
  await expect(page.locator('#lens-state')).toContainText('has matched itself');
  await expect(page.locator('#lens-reset')).toBeVisible();
  await shot(page, '33-matched-by-itself');

  await page.keyboard.press('Escape');
  await page.locator('.hud [data-record="record-menu"]').click();
  await page.locator('[data-record="record-last-minute"]').click();
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.locator('[data-record="capture-save"]').click(),
  ]);
  const facts = unzip(await downloadedBytes(download)).get('capture_metadata.json') ?? '';
  expect(facts).toContain('has matched itself');
  expect(facts).not.toContain("It hasn't yet");
  await page.locator('[data-record="capture-delete"]').click();
  await expect(page.locator('#capture-dialog')).toBeHidden();
  await page.waitForTimeout(1_000);

  await page.reload();
  const usedAgain = /camera-match\] remembered=v1.*used=true/;
  const restored = page.waitForEvent('console', (message) => usedAgain.test(message.text()));
  await startAr(page);
  await restored;

  await page.locator('[data-action="show-lens"]').click();
  await page.locator('#lens-reset').click();
  await expect(page.locator('#lens-words')).toContainText('standard camera view');
  expect(await remembered()).toBe('');
});
