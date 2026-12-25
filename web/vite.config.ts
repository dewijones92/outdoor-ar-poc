import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vite';
import { VitePWA } from 'vite-plugin-pwa';

const sharedBrain = fileURLToPath(
  new URL('../shared/build/dist/js/productionLibrary/outdoor-ar-shared.mjs', import.meta.url),
);

export default defineConfig({
  define: {
    __APP_VERSION__: JSON.stringify(process.env.npm_package_version ?? 'dev'),
    __APP_COMMIT__: JSON.stringify(process.env.GITHUB_SHA?.slice(0, 7) ?? 'dev'),
    __APP_BUILT_AT__: JSON.stringify(new Date().toISOString()),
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
        globPatterns: ['**/*.{js,css,html,svg,png,jpg,webp,ico,webmanifest}'],
        maximumFileSizeToCacheInBytes: 5 * 1024 * 1024,
      },
    }),
  ],
});
