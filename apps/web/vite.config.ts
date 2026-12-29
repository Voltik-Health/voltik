/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react';
import { msw } from 'msw/vite';
import { defineConfig, type Connect, type Plugin } from 'vite';

// Where `/v1` goes during development: the API on this machine (README, "With the
// real API"). VOLTIK_API_PROXY points it at staging, or at the mock server of the
// contract (api/README.md). Staging and production serve the web and the API on the
// same domain, so the app always calls the relative path `/v1` and needs no API URL
// at build time.
const apiTarget = process.env.VOLTIK_API_PROXY ?? 'http://localhost:8080';

// The presentation page (public/apresentacao) is not part of the React app. Without
// this, Vite would answer its address with index.html, as it does for the pages of
// React Router. nginx.conf does the same on our server.
const openPresentation: Connect.NextHandleFunction = (request, _response, next) => {
  if (/^\/apresentacao\/?$/.test(request.url ?? '')) request.url = '/apresentacao/index.html';
  next();
};
const presentation: Plugin = {
  name: 'presentation-page',
  configureServer: (server) => void server.middlewares.use(openPresentation),
  configurePreviewServer: (server) => void server.middlewares.use(openPresentation),
};

export default defineConfig(({ mode }) => ({
  // The demo answers `/v1` inside the browser (src/demo). Its worker only exists in that mode.
  plugins: [react(), presentation, mode === 'demo' && msw({ mode: 'worker-only' })],
  server: {
    port: 5173,
    proxy: {
      '/v1': { target: apiTarget, changeOrigin: true },
    },
  },
  preview: { port: 3000 },
  build: {
    target: 'es2022',
    sourcemap: false,
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    css: true,
    include: ['src/**/*.test.{ts,tsx}', 'scripts/**/*.test.mjs'],
  },
}));
