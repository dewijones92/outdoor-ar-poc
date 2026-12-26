import { expect, type Page } from '@playwright/test';

export async function waitForOfflineCopy(page: Page): Promise<void> {
  await page.evaluate(async () => {
    const tooLate = new Promise((_, reject) => {
      window.setTimeout(() => reject(new Error('The offline copy was not ready within 60 seconds')), 60_000);
    });
    await Promise.race([navigator.serviceWorker.ready, tooLate]);
  });
  await page.reload();
  await expect
    .poll(() => page.evaluate(() => navigator.serviceWorker.controller !== null), {
      message: 'the page is opened by its own offline copy',
    })
    .toBe(true);
}

export async function leaveApp(page: Page): Promise<void> {
  await page.goto('about:blank');
}

export async function filesMissingOffline(page: Page): Promise<string[]> {
  return page.evaluate(async () => {
    const registration = await navigator.serviceWorker.ready;
    const worker = registration.active?.scriptURL;
    if (!worker) throw new Error('There is no offline copy');
    const code = await (await fetch(worker, { cache: 'no-store' })).text();
    const listed = [...code.matchAll(/["']?url["']?:\s*["']([^"']+)["']/g)].map((found) => found[1]);
    if (listed.length === 0) throw new Error('The offline copy lists no files');
    const addresses = listed.map((file) => new URL(file, registration.scope).href);
    const kept = await Promise.all(addresses.map((address) => caches.match(address, { ignoreSearch: true })));
    return addresses.filter((_, index) => kept[index]?.ok !== true);
  });
}
