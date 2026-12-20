import { defineConfig } from '@playwright/test';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import base from './playwright.config';
import auth from './playwright.auth.config';
import autosave from './playwright.autosave.config';

// A clean integrated-main app can run against an explicitly separate harness checkout.
const harness = fileURLToPath(new URL('..', import.meta.url));
const app = resolve(process.env.DOCINTEL_ACCEPTANCE_APP_ROOT || harness);
const track = process.env.DOCINTEL_ACCEPTANCE_TRACK || 'native-tesseract';
if (!['native-tesseract', 'google-synthetic-transport'].includes(track))
  throw Error('Choose an explicit native-tesseract or google-synthetic-transport track');
const suite = process.env.DOCINTEL_ACCEPTANCE_SUITE || 'native';
if (!['native', 'regression', 'session', 'autosave'].includes(suite))
  throw Error('Choose native, regression, session or autosave acceptance suite');
if (track === 'google-synthetic-transport' && !['native', 'regression'].includes(suite))
  throw Error('Google synthetic transport belongs to its explicit native/regression track');
const template = suite === 'session' ? auth : suite === 'autosave' ? autosave : base;
if (!Array.isArray(template.webServer)) throw Error('Expected separate API and web servers');
export default defineConfig({
  ...template,
  testMatch:
    track === 'google-synthetic-transport'
      ? 'gemini.mock.ts'
      : suite === 'native'
        ? ['invoice.spec.ts', 'application.spec.ts']
        : template.testMatch,
  webServer: [
    {
      ...template.webServer[0],
      cwd: app,
      command:
        track === 'google-synthetic-transport'
          ? 'uv run --project backend --locked python scripts/e2e_google_mock.py'
          : template.webServer[0].command,
    },
    { ...template.webServer[1], cwd: resolve(app, 'frontend') },
  ],
});
