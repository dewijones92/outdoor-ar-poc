import { devices, expect, test, type BrowserContext, type Page } from '@playwright/test';
import { keptEngineCaches, turnExperiment } from './fake8thWall';
import {
  allowMotionSensors,
  holdPhoneUpright,
  logBrowser,
  shot,
  startAr,
  turnPhoneTo,
  waitForNoticesToGo,
} from './phone';

const ENGINE = 'engine/8thwall-1.0.0/';
const READY_WITHIN_MS = 90_000;

// SHA-256 of the files in the published npm package, as the public package listing gives them.
const PUBLISHED: Record<string, string> = {
  LICENSE: '7RZv8eUALNdVfyxZWiOYsJLnZIEHDmvDslPlFRfzrmE=',
  'xr.js': 's5c5NoYvTLd64y0k8lPYoOix3k+ioM9oiDN0KInugp0=',
  'xr-slam.js': 'OY9nXJIIkq/UUh1Rlt8ra4obipC2pcdJz1rRpuCoUnA=',
};

interface Seen {
  readonly addresses: string[];
  readonly foreign: string[];
  readonly blocked: string[];
  readonly errors: string[];
}

type LeakWindow = Window & { noteForTheTest?: (kind: 'foreign' | 'blocked', what: string) => Promise<void> };

test.use({
  viewport: { width: 412, height: 915 },
  userAgent: devices['iPhone 13'].userAgent,
  hasTouch: true,
});
test.describe.configure({ timeout: 240_000 });
test.beforeEach(async ({ page }) => {
  logBrowser(page);
  await allowMotionSensors(page);
});

function isOurOwn(address: string, home: string): boolean {
  const url = new URL(address);
  if (url.protocol === 'data:' || url.protocol === 'about:') return true;
  return url.origin === new URL(home).origin;
}

// Playwright sees requests, sockets and workers. A page can also reach out in ways that it does not see, or be stopped
// by the page's lock before there is anything to see, so the page itself reports those.
async function watchForLeaks(context: BrowserContext, page: Page, home: string): Promise<Seen> {
  const seen: Seen = { addresses: [], foreign: [], blocked: [], errors: [] };
  const noteForeign = (kind: string, address: string) => {
    seen.foreign.push(`${kind} ${address}`);
    console.log(`dewidebug [privacy] foreign ${kind} ${address}`);
  };
  const noteAddress = (kind: string, address: string) => {
    seen.addresses.push(address);
    if (!isOurOwn(address, home)) noteForeign(kind, address);
  };
  context.on('request', (request) => noteAddress('request', request.url()));
  context.on('serviceworker', (worker) => noteAddress('service worker', worker.url()));
  page.on('websocket', (socket) => noteForeign('websocket', socket.url()));
  page.on('worker', (worker) => noteAddress('worker', worker.url()));
  page.on('pageerror', (error) => seen.errors.push(error.message));
  page.on('console', (message) => {
    const text = message.text();
    if (/Content Security Policy/i.test(text)) seen.blocked.push(text);
    if (/the engine (did not start|reported an error|did not stop cleanly)/.test(text)) seen.errors.push(text);
  });
  await context.exposeFunction('noteForTheTest', (kind: 'foreign' | 'blocked', what: string) => {
    if (kind === 'foreign') {
      noteForeign('attempt', what);
      return;
    }
    seen.blocked.push(what);
    console.log(`dewidebug [privacy] blocked ${what}`);
  });
  await context.addInitScript(() => {
    const report = (kind: 'foreign' | 'blocked', what: string) => {
      void (window as LeakWindow).noteForTheTest?.(kind, what);
    };
    window.addEventListener('securitypolicyviolation', (event) =>
      report('blocked', `${event.violatedDirective} ${event.blockedURI} from ${event.sourceFile}`),
    );
    const beacon = navigator.sendBeacon.bind(navigator);
    navigator.sendBeacon = (url, data) => {
      report('foreign', `beacon ${String(url)}`);
      return beacon(url, data);
    };
    const names = window as unknown as Record<string, unknown>;
    for (const name of ['RTCPeerConnection', 'WebTransport', 'WebSocket', 'EventSource']) {
      const original = names[name];
      if (typeof original !== 'function') continue;
      names[name] = new Proxy(original, {
        construct: (target, parameters, newTarget) => {
          report('foreign', `${name} ${JSON.stringify(parameters[0] ?? '')}`);
          return Reflect.construct(target, parameters, newTarget) as object;
        },
      });
    }
  });
  return seen;
}

async function consoleSays(page: Page, words: string): Promise<void> {
  const said = await page.waitForEvent('console', {
    predicate: (message) => message.text().includes(words) || message.text().includes('[walk] not started'),
    timeout: READY_WITHIN_MS,
  });
  expect(said.text()).toContain(words);
}

async function openWithTheExperimentOn(page: Page): Promise<void> {
  await page.goto('./');
  await holdPhoneUpright(page);
  await turnExperiment(page, true);
  await startAr(page);
  await waitForNoticesToGo(page);
}

async function useTheRealEngine(page: Page): Promise<void> {
  await Promise.all([
    consoleSays(page, '[walk] engine ready version='),
    consoleSays(page, '[walk] engine camera status=hasVideo'),
    page.locator('#walk-start').click(),
  ]);
  for (const alpha of [5, 12, 4, 0]) await turnPhoneTo(page, alpha);
  await page.waitForTimeout(12_000);
  await expect(page.locator('#walk-stop'), 'the engine is still running').toBeVisible();
}

async function stopTheRealEngine(page: Page): Promise<void> {
  const stopped = consoleSays(page, '[walk] engine stopped hadRun=true problem=none');
  await page.locator('#walk-stop').click();
  await stopped;
  await expect(page.locator('#walk-start')).toBeVisible();
  await expect(page.locator('.walk-camera')).toHaveCount(0);
}

for (const isLocked of [true, false]) {
  test.describe(isLocked ? 'with the lock on the page' : 'without the lock on the page', () => {
    test.use({ bypassCSP: !isLocked });

    const title = `the real engine contacts nobody ${isLocked ? 'and the lock stops nothing' : 'when nothing stops it'}`;
    test(title, async ({ page, context, baseURL }) => {
      const seen = await watchForLeaks(context, page, baseURL ?? '');
      await openWithTheExperimentOn(page);
      await useTheRealEngine(page);
      if (isLocked) await shot(page, '68-real-engine-with-a-fake-camera');
      await stopTheRealEngine(page);
      await page.waitForTimeout(5_000);

      expect(seen.addresses.some((address) => address.endsWith(`${ENGINE}xr.js`)), 'the real file was used').toBe(true);
      expect.soft(seen.foreign, 'addresses that are not our own site').toEqual([]);
      if (isLocked) expect.soft(seen.blocked, 'what the lock had to stop').toEqual([]);
      expect.soft(seen.errors, 'errors of the engine').toEqual([]);
    });
  });
}

test('the watch and the lock both notice an attempt to reach another site', async ({ page, context, baseURL }) => {
  const seen = await watchForLeaks(context, page, baseURL ?? '');
  await page.goto('./');

  await page.evaluate(async () => {
    navigator.sendBeacon('https://elsewhere.invalid/beacon', 'x');
    await fetch('https://elsewhere.invalid/fetch').catch(() => {});
  });

  await expect.poll(() => seen.foreign.join(' ')).toContain('https://elsewhere.invalid/beacon');
  await expect.poll(() => seen.blocked.join(' ')).toContain('https://elsewhere.invalid/fetch');
});

test('the engine is served exactly as it was published, with its licence', async ({ page }) => {
  await page.goto('./');

  const served = await page.evaluate(
    async ({ folder, names }) => {
      const hashes: Record<string, string> = {};
      for (const name of names) {
        const bytes = await (await fetch(`./${folder}${name}`)).arrayBuffer();
        const hash = new Uint8Array(await crypto.subtle.digest('SHA-256', bytes));
        hashes[name] = btoa(String.fromCharCode(...hash));
      }
      return hashes;
    },
    { folder: ENGINE, names: Object.keys(PUBLISHED) },
  );

  expect(served).toEqual(PUBLISHED);
});

test('the engine is not among the files that every visitor downloads', async ({ request }) => {
  const worker = await (await request.get('./sw.js')).text();

  expect(worker).toContain('index.html');
  expect(worker).toContain('outdoor-ar-walk-engine-1.0.0');
  for (const name of ['xr.js', 'xr-slam.js', 'xr-face.js', 'media-worker', 'semantics-worker']) {
    expect(worker, `${name} is not in the list`).not.toContain(name);
  }
});

test('the service worker never keeps the engine by itself, so deleted files stay deleted', async ({ page }) => {
  await page.goto('./');
  await page.evaluate(async () => void (await navigator.serviceWorker.ready));
  await page.reload();
  await expect.poll(() => page.evaluate(() => navigator.serviceWorker.controller !== null)).toBe(true);

  const bytes = await page.evaluate(async (url) => (await (await fetch(url)).blob()).size, `./${ENGINE}xr.js`);
  await page.waitForTimeout(2_000);

  expect(bytes).toBeGreaterThan(500_000);
  expect(await keptEngineCaches(page)).toEqual([]);
});

test('after the first use the real engine also starts without internet, until it is turned off', async ({
  page,
  context,
}) => {
  await openWithTheExperimentOn(page);
  await useTheRealEngine(page);
  await stopTheRealEngine(page);
  await page.evaluate(async () => void (await navigator.serviceWorker.ready));
  await page.reload();
  await expect.poll(() => page.evaluate(() => navigator.serviceWorker.controller !== null)).toBe(true);

  await context.setOffline(true);
  await page.reload();
  await holdPhoneUpright(page);
  await startAr(page);
  await waitForNoticesToGo(page);
  await useTheRealEngine(page);
  await stopTheRealEngine(page);

  await turnExperiment(page, false);
  await expect.poll(() => keptEngineCaches(page)).toEqual([]);
});
