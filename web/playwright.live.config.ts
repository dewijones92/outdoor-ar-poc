import { defineConfig, devices } from '@playwright/test';

const site = process.env.LIVE_SITE;
const commit = process.env.GITHUB_SHA?.slice(0, 7);
if (!site || !commit) throw new Error('Set LIVE_SITE to the published address and GITHUB_SHA to the released commit');

export default defineConfig({
  testDir: 'tests/live',
  outputDir: 'test-results/live',
  workers: 1,
  maxFailures: 1,
  metadata: { commit },
  reporter: [
    ['list'],
    ['github'],
    ['html', { open: 'never', outputFolder: 'playwright-report' }],
    ['junit', { outputFile: 'test-results/live/junit.xml' }],
  ],
  use: {
    ...devices['Desktop Chrome'],
    baseURL: site.endsWith('/') ? site : `${site}/`,
    viewport: { width: 412, height: 915 },
    permissions: ['camera', 'geolocation'],
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    launchOptions: {
      args: [
        '--use-fake-ui-for-media-stream',
        '--use-fake-device-for-media-stream',
        '--use-angle=swiftshader',
        '--enable-unsafe-swiftshader',
      ],
    },
  },
});
