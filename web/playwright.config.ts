import { defineConfig, devices } from '@playwright/test';

const chromium = {
  ...devices['Desktop Chrome'],
  permissions: ['camera', 'geolocation'],
  geolocation: { latitude: 52.0, longitude: -4.0, accuracy: 4 },
  launchOptions: {
    args: [
      '--use-fake-ui-for-media-stream',
      '--use-fake-device-for-media-stream',
      '--use-angle=swiftshader',
      '--enable-unsafe-swiftshader',
    ],
  },
};
const iPhone = devices['iPhone 11 Pro Max'];

export default defineConfig({
  testDir: 'tests/e2e',
  outputDir: 'test-results/e2e',
  timeout: 60_000,
  fullyParallel: false,
  workers: 1,
  reporter: [
    ['list'],
    ['html', { open: 'never', outputFolder: 'playwright-report' }],
    ['junit', { outputFile: 'test-results/smoke/junit.xml' }],
  ],
  use: {
    baseURL: 'http://localhost:4173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  expect: {
    toHaveScreenshot: {
      pathTemplate: 'tests/approved-pictures/{projectName}/{arg}{ext}',
      stylePath: 'tests/e2e/held-still.css',
      threshold: 0.15,
      maxDiffPixelRatio: 0.002,
    },
  },
  projects: [
    {
      name: 'chromium',
      testIgnore: [
        '**/webkit.spec.ts',
        '**/update.spec.ts',
        '**/*-pictures.spec.ts',
        '**/eighthWallReal.spec.ts',
      ],
      use: chromium,
    },
    {
      name: 'walk-engine',
      testMatch: '**/eighthWallReal.spec.ts',
      use: chromium,
    },
    {
      name: 'webkit',
      testMatch: ['**/webkit.spec.ts', '**/saved-data.spec.ts'],
      use: iPhone,
    },
    {
      name: 'update',
      testMatch: '**/update.spec.ts',
      use: { ...chromium, baseURL: 'http://localhost:4174' },
    },
    {
      name: 'pictures-phone',
      testMatch: '**/phone-pictures.spec.ts',
      use: { ...chromium, viewport: { width: 412, height: 915 } },
    },
    {
      name: 'pictures-iphone',
      testMatch: '**/iphone-pictures.spec.ts',
      use: iPhone,
    },
  ],
  webServer: [
    {
      command: 'npm run preview -- --port 4173 --strictPort',
      url: 'http://localhost:4173',
      reuseExistingServer: false,
      timeout: 60_000,
    },
    {
      command: 'node tests/e2e/updateServer.mjs',
      url: 'http://localhost:4174/ready',
      reuseExistingServer: false,
      timeout: 60_000,
      stdout: 'pipe',
    },
  ],
});
