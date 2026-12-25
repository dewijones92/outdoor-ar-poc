import { expect, test } from '@playwright/test';
import {
  createScene,
  downloadedBytes,
  holdPhoneUpright,
  logBrowser,
  shot,
  startAr,
  unzip,
  waitForNoticesToGo,
} from './phone';

const HERE = { latitude: 52.34567, longitude: -4.76543, accuracy: 4 };
const ONE_STEP_AWAY = { latitude: 52.34568, longitude: -4.76544, accuracy: 4 };
const SCENE_NAME = 'Hidden name';

test.use({ viewport: { width: 412, height: 915 }, geolocation: HERE });

test.beforeEach(({ page }) => logBrowser(page));

test('a recording is saved as one file that never says where the phone is', async ({ page, context }) => {
  test.setTimeout(120_000);
  await page.goto('./');
  await holdPhoneUpright(page);
  await page.getByRole('button', { name: 'Record a problem' }).click();
  await expect(page.locator('#record-contents li')).toHaveCount(4);
  await expect(page.locator('#record-video')).not.toBeChecked();
  await shot(page, '05-record-a-problem');
  await page.locator('[data-record="record-start"]').click();
  await expect(page.locator('#recording-bar')).toBeVisible();

  await startAr(page);
  await createScene(page, SCENE_NAME);
  await page.waitForTimeout(1_200);
  await context.setGeolocation(ONE_STEP_AWAY);
  await expect(page.locator('#scene-status')).toContainText('Spot saved', { timeout: 30_000 });
  await waitForNoticesToGo(page);
  await expect(page.locator('#recording-time')).toHaveText(/^\d:\d\d$/);
  await shot(page, '06-recording');

  await page.locator('[data-record="record-stop"]').click();
  await expect(page.locator('#capture-dialog')).toBeVisible();
  await expect(page.locator('#recording-bar')).toBeHidden();
  await page.locator('#capture-note').fill('The cube slid left');
  await shot(page, '07-recording-ready');
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.locator('[data-record="capture-save"]').click(),
  ]);

  expect(download.suggestedFilename()).toMatch(/^capture_\d{8}_\d{6}_[a-z0-9]+\.zip$/);
  const bytes = await downloadedBytes(download);
  const files = unzip(bytes);
  expect([...files.keys()]).toEqual([
    'capture_metadata.json',
    'telemetry.csv',
    'sensor_trace.json',
    'motion.csv',
    'events.jsonl',
  ]);
  expect(JSON.parse(files.get('capture_metadata.json') ?? '')).toMatchObject({ userNote: 'The cube slid left' });
  expect(JSON.parse(files.get('sensor_trace.json') ?? '').frames.length).toBeGreaterThan(10);
  expect(files.get('telemetry.csv')?.split('\n').length).toBeGreaterThan(10);
  expect(files.get('motion.csv')).toContain('deviceorientation_absolute');
  expect(files.get('events.jsonl')).toContain('accuracy_m=4.0');
  const events = (files.get('events.jsonl') ?? '').trim().split('\n');
  events.forEach((line) => expect(() => JSON.parse(line)).not.toThrow());

  const everything = [...files.values()].join('\n');
  for (const secret of ['52.345', '-4.765', '"latitude"', '"longitude"', SCENE_NAME]) {
    expect(everything, `The file must not contain ${secret}`).not.toContain(secret);
  }
});

test('a recording cut off by a reload is offered again and can be deleted', async ({ page }) => {
  await page.goto('./');
  await page.getByRole('button', { name: 'Record a problem' }).click();
  await page.locator('[data-record="record-start"]').click();
  await page.waitForTimeout(4_000);

  await page.reload();
  await expect(page.locator('#unfinished-dialog')).toBeVisible();
  await shot(page, '08-unsent-recording');
  await page.locator('[data-record="unfinished-keep"]').click();
  await expect(page.locator('#capture-size')).toContainText('.zip');
  await page.locator('[data-record="capture-delete"]').click();
  await expect(page.locator('#capture-dialog')).toBeHidden();
  await page.waitForTimeout(1_000);

  await page.reload();
  await page.waitForTimeout(1_500);
  await expect(page.locator('#unfinished-dialog')).toBeHidden();
});

test('the last minute can be reported after something went wrong', async ({ page }) => {
  await page.goto('./');
  await holdPhoneUpright(page);
  await startAr(page);
  await page.waitForTimeout(1_000);
  await page.locator('.hud [data-record="record-menu"]').click();
  await page.locator('[data-record="record-last-minute"]').click();

  await expect(page.locator('#capture-dialog')).toBeVisible();
  await expect(page.locator('#capture-size')).toContainText('KB');
});
