import { defineConfig } from '@playwright/test';
import base from './playwright.config';

if (!Array.isArray(base.webServer)) throw Error('Expected separate API and web servers');
export default defineConfig({
  ...base,
  testMatch: 'google.live.ts',
  timeout: 240000,
  retries: 0,
  use: { ...base.use, trace: 'off' },
  webServer: [
    {
      ...base.webServer[0],
      command: 'uv run --project backend --locked python scripts/e2e_google_live.py',
    },
    base.webServer[1],
  ],
});
