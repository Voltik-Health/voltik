/// <reference types="vitest/config" />
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// Dev: `/v1` goes to the Prism mock server of the API contract (api/README.md).
// Point VOLTIK_API_PROXY at staging to try the real API instead.
// Staging and production serve the web and the API on the same domain, so the
// app always calls the relative path `/v1` and needs no API URL at build time.
const apiTarget = process.env.VOLTIK_API_PROXY ?? 'http://localhost:4010';

export default defineConfig({
  plugins: [react()],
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
});
