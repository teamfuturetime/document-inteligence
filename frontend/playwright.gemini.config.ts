import { defineConfig } from '@playwright/test';
import base from './playwright.config';

if (!Array.isArray(base.webServer)) throw Error('Expected separate API and web servers');
export default defineConfig({
  ...base,
  testMatch: 'gemini.mock.ts',
  webServer: [
    {
      ...base.webServer[0],
      command: 'uv run --project backend --locked python scripts/e2e_google_mock.py',
    },
    base.webServer[1],
  ],
});
