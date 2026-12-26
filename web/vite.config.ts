import { cpSync, readFileSync, statSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { defineConfig, type Plugin } from 'vite';
import { VitePWA } from 'vite-plugin-pwa';

const sharedBrain = fileURLToPath(
  new URL('../shared/build/dist/js/productionLibrary/outdoor-ar-shared.mjs', import.meta.url),
);

const enginePackage = new URL('./node_modules/@8thwall/engine-binary/', import.meta.url);
const engineVersion: string = JSON.parse(readFileSync(new URL('package.json', enginePackage), 'utf8')).version;
const walkEngine = {
  version: engineVersion,
  folder: `engine/8thwall-${engineVersion}/`,
  cachePrefix: 'outdoor-ar-walk-engine-',
  files: ['xr.js', 'xr-slam.js'].map((name) => ({
    name,
    bytes: statSync(new URL(`dist/${name}`, enginePackage)).size,
  })),
};

// The licence allows the engine only in its original form, so the whole folder is copied, notices and all, and no build
// step reads or changes it.
function copyWalkEngine(): Plugin {
  let target = '';
  return {
    name: 'copy-walk-engine',
    apply: 'build',
    configResolved: (config) => {
      target = resolve(config.root, config.build.outDir, walkEngine.folder);
    },
    writeBundle: () => cpSync(fileURLToPath(new URL('dist/', enginePackage)), target, { recursive: true }),
  };
}

const contentSecurityPolicy = [
  "default-src 'self'",
  "script-src 'self' 'wasm-unsafe-eval'",
  "worker-src 'self' blob:",
  "connect-src 'self' blob: data:",
  "img-src 'self' blob: data:",
  "media-src 'self' blob: mediastream:",
  "style-src 'self' 'unsafe-inline'",
  "object-src 'none'",
  "frame-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
].join('; ');

// Only the built app has this lock: the development server puts scripts into the page that it would refuse.
function lockThePage(): Plugin {
  return {
    name: 'lock-the-page',
    apply: 'build',
    transformIndexHtml: () => [
      {
        tag: 'meta',
        attrs: { 'http-equiv': 'Content-Security-Policy', content: contentSecurityPolicy },
        injectTo: 'head-prepend',
      },
    ],
  };
}

export default defineConfig({
  define: {
    __APP_VERSION__: JSON.stringify(process.env.npm_package_version ?? 'dev'),
    __APP_COMMIT__: JSON.stringify(process.env.GITHUB_SHA?.slice(0, 7) ?? 'dev'),
    __APP_BUILT_AT__: JSON.stringify(new Date().toISOString()),
    __WALK_ENGINE__: JSON.stringify(walkEngine),
  },
  base: process.env.WEB_BASE ?? '/',
  resolve: {
    alias: {
      '@shared/brain': sharedBrain,
    },
  },
  server: {
    fs: {
      allow: ['..'],
    },
  },
  build: {
    target: 'es2020',
    rollupOptions: {
      input: {
        main: fileURLToPath(new URL('./index.html', import.meta.url)),
        capabilities: fileURLToPath(new URL('./capabilities.html', import.meta.url)),
      },
    },
  },
  plugins: [
    copyWalkEngine(),
    lockThePage(),
    VitePWA({
      registerType: 'prompt',
      injectRegister: 'script',
      pwaAssets: {
        config: true,
      },
      manifest: {
        name: 'Outdoor AR',
        short_name: 'Outdoor AR',
        description: 'Place 3D objects outdoors and find them again in the same spot.',
        theme_color: '#ffffff',
        background_color: '#ffffff',
        display: 'fullscreen',
        orientation: 'portrait',
        start_url: '.',
        scope: '.',
      },
      workbox: {
        globPatterns: ['**/*.{js,css,html,svg,png,jpg,webp,ico}'],
        globIgnores: ['**/node_modules/**/*', 'engine/**'],
        maximumFileSizeToCacheInBytes: 5 * 1024 * 1024,
        runtimeCaching: [
          {
            urlPattern: new RegExp(`/${walkEngine.folder.replaceAll('.', '\\.')}`),
            handler: 'CacheFirst',
            // Only the page stores the engine's files. If the service worker did too, a late request could bring back
            // what the person has just deleted.
            options: {
              cacheName: `${walkEngine.cachePrefix}${engineVersion}`,
              plugins: [{ cacheWillUpdate: () => Promise.resolve(null) }],
            },
          },
        ],
      },
    }),
  ],
});
