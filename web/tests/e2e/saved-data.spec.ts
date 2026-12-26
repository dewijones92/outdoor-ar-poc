import { devices, expect, test, type Page } from '@playwright/test';
import { pretendToBeAWholePhone } from './fake8thWall';
import { downloadedBytes, logBrowser, startAr, unzip, waitForNoticesToGo } from './phone';
import { FRONT, expectMiddleOfScreen, openPictureSheet } from './pictures';
import { SAVED_DATA, WALK_EXPERIMENT_TURNED_ON_IN_DECEMBER_2026, type SavedData } from './savedDataSamples';

test.beforeEach(({ page }) => logBrowser(page));

async function putOnThePhone(page: Page, saved: SavedData): Promise<void> {
  await page.goto('./capabilities.html');
  await page.evaluate(async ({ localStorage: texts, picture, recording }) => {
    const open = (name: string, create: (database: IDBDatabase) => void) =>
      new Promise<IDBDatabase>((resolve, reject) => {
        const request = indexedDB.open(name, 1);
        request.onupgradeneeded = () => create(request.result);
        request.onsuccess = () => resolve(request.result);
        request.onerror = () => reject(request.error);
      });
    const write = (database: IDBDatabase, stores: string[], change: (transaction: IDBTransaction) => void) =>
      new Promise<void>((resolve, reject) => {
        const transaction = database.transaction(stores, 'readwrite');
        transaction.oncomplete = () => {
          database.close();
          resolve();
        };
        transaction.onerror = () => reject(transaction.error);
        change(transaction);
      });

    for (const [key, text] of Object.entries(texts)) window.localStorage.setItem(key, text);

    const pictures = await open('outdoor-ar-360-picture', (created) => {
      created.createObjectStore('chosen');
    });
    const bytes = Uint8Array.from(atob(picture.base64), (character) => character.charCodeAt(0)).buffer;
    await write(pictures, ['chosen'], (transaction) => {
      transaction.objectStore('chosen').put({ bytes, type: picture.type }, 'picture');
      transaction.objectStore('chosen').put({ opacityPercent: picture.opacityPercent }, 'settings');
    });

    const recordings = await open('outdoor-ar-diagnostics', (created) => {
      created.createObjectStore('headers', { keyPath: 'id' });
      created.createObjectStore('parts');
    });
    const { id, savedAtMs, facts, startMs, endMs } = recording;
    const part = {
      kind: 'data',
      startMs,
      endMs,
      frames: Float64Array.from(recording.frames),
      readings: Float64Array.from(recording.readings, (number) => number ?? Number.NaN),
      eventTimes: Float64Array.from(recording.eventTimes),
      eventTexts: [...recording.eventTexts],
    };
    await write(recordings, ['headers', 'parts'], (transaction) => {
      transaction.objectStore('headers').put({ id, savedAtMs, facts: [...facts] });
      transaction.objectStore('parts').put(part, [id, 0]);
    });
  }, saved);
}

for (const saved of SAVED_DATA) {
  test(`scenes, picture, lens and recording saved in ${saved.writtenBy} still open`, async ({ page }) => {
    await putOnThePhone(page, saved);
    await page.goto('./');

    await expect(page.locator('#unfinished-dialog')).toBeVisible();
    await page.locator('[data-record="unfinished-keep"]').click();
    const [download] = await Promise.all([
      page.waitForEvent('download'),
      page.locator('[data-record="capture-save"]').click(),
    ]);
    expect(download.suggestedFilename()).toContain('abc1234');
    const files = unzip(await downloadedBytes(download));
    expect(JSON.parse(files.get('sensor_trace.json') ?? '').frames).toHaveLength(3);
    expect(files.get('motion.csv')?.trim().split('\n')).toHaveLength(4);
    expect(files.get('events.jsonl')).toContain('new-scene');
    await page.locator('[data-record="capture-delete"]').click();
    await expect(page.locator('#capture-dialog')).toBeHidden();
    await expect(page.locator('#install')).toBeHidden();

    const measured = /camera-match\] remembered=v1 lens=64\.25 .*used=true/;
    await Promise.all([
      page.waitForEvent('console', (message) => measured.test(message.text())),
      page.waitForEvent('console', (message) => message.text().includes('[lens] degrees=70.25 matchedByHand=true')),
      startAr(page),
    ]);
    await waitForNoticesToGo(page);

    await openPictureSheet(page);
    await page.locator('[data-action="show-kept-sphere"]').click();
    await expect(page.locator('#sphere-opacity-text')).toHaveText('40%');
    await expectMiddleOfScreen(page, [FRONT[0], FRONT[1], FRONT[2], 102]);
    await page.locator('[data-action="close-sphere-controls"]').click();

    await page.locator('[data-action="show-scenes"]').click();
    const scene = page.locator('#scene-list li').filter({ hasText: 'Kept garden' });
    await expect(scene).toContainText('2 obj');
    await scene.getByRole('button', { name: 'Open' }).click();
    await expect(page.locator('#scene-name')).toHaveText('Kept garden');
  });
}

test.describe('on an iPhone', () => {
  test.use({ userAgent: devices['iPhone 13'].userAgent, hasTouch: true });

  test('the walk-around experiment turned on in December 2026 is still on', async ({ page }) => {
    await pretendToBeAWholePhone(page);
    await page.goto('./capabilities.html');
    await page.evaluate(
      ({ key, text }) => window.localStorage.setItem(key, text),
      WALK_EXPERIMENT_TURNED_ON_IN_DECEMBER_2026,
    );
    await page.goto('./');

    await expect(page.locator('#start [data-walk-experiment]')).toHaveText('Experiment: on');
  });
});
