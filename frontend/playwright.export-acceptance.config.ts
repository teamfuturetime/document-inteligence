import { defineConfig } from '@playwright/test';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import base from './playwright.config';

// A clean integrated-main app can run against an explicitly separate harness checkout.
const harness = fileURLToPath(new URL('..', import.meta.url));
const app = resolve(process.env.DOCINTEL_ACCEPTANCE_APP_ROOT || harness);
const track = process.env.DOCINTEL_ACCEPTANCE_TRACK || 'native-tesseract';
if (!['native-tesseract', 'google-synthetic-transport'].includes(track))
  throw Error('Choose an explicit native-tesseract or google-synthetic-transport track');
if (!Array.isArray(base.webServer)) throw Error('Expected separate API and web servers');
export default defineConfig({
  ...base,
  testMatch:
    track === 'native-tesseract' ? ['invoice.spec.ts', 'application.spec.ts'] : 'gemini.mock.ts',
  webServer: [
    {
      ...base.webServer[0],
      cwd: app,
      command:
        track === 'native-tesseract'
          ? 'uv run --project backend --locked python scripts/e2e_backend.py'
          : 'uv run --project backend --locked python scripts/e2e_google_mock.py',
    },
    { ...base.webServer[1], cwd: resolve(app, 'frontend') },
  ],
});
