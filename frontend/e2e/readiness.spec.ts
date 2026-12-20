import { openLibrary } from './navigation';
import { openIntroduction, openWorkspace } from './navigation';
import { expect, test, type Page } from '@playwright/test';
import ready from '../../contracts/examples/readiness-ready.json' with { type: 'json' };
import notReady from '../../contracts/examples/readiness-not-ready.json' with { type: 'json' };
import type { DocumentDetail } from '../src/features/documents/api';
import type { Capabilities } from '../src/lib/api';

// Explicit HTTP/session/inference doubles. Native health/readiness/ownership
// continue to run in the existing backend, native and authenticated CI suites.
async function backend(page: Page) {
  let phase: 'ready' | 'not_ready' | 'offline' = 'not_ready';
  let owner = 'alpha';
  let expired = false;
  let failUpload = true;
  let serverModel: string | null = null;
  let holdList: (() => Promise<void>) | null = null;
  const documents = new Map<string, DocumentDetail>();
  for (const name of ['alpha', 'beta'])
    documents.set(name, {
      document_id: `${name}-doc`,
      document_type: 'hoa_don',
      filename: `${name}-synthetic.png`,
      data_origin: 'synthetic',
      input_sha256: 'a'.repeat(64),
      image_width: 100,
      image_height: 100,
      created_at: '2026-11-20T00:00:00Z',
      latest_run_id: `${name}-run`,
      status: 'succeeded',
      image_url: '/readiness-image',
      is_latest_run: true,
      definitions: [
        { field_id: 'seller_name', label: 'Đơn vị bán hàng', value_type: 'text', required: true },
      ],
      run: {
        run_id: `${name}-run`,
        status: 'succeeded',
        created_at: '2026-11-20T00:00:00Z',
        fields: [],
        spans: [],
      },
      review: {
        revision: 1,
        review_status: 'draft',
        saved_at: '2026-11-20T00:00:00Z',
        fields: { seller_name: { is_reviewed: false, reviewed_value: null } },
        effective_data: { seller_name: `${name} seller` },
        validation_issues: [],
      },
    });
  const stats = {
    readiness: 0,
    capabilities: 0,
    sessions: 0,
    uploads: 0,
    reviews: 0,
    keys: [] as string[],
  };
  await page.route('**/readiness-image?*', (route) =>
    route.fulfill({
      contentType: 'image/svg+xml',
      body: '<svg xmlns="http://www.w3.org/2000/svg"/>',
    }),
  );
  await page.route('**/api/v1/**', async (route) => {
    const path = new URL(route.request().url()).pathname;
    const observedOwner = owner;
    const doc = documents.get(observedOwner)!;
    if (path.endsWith('/readiness')) stats.readiness++;
    if (path.endsWith('/auth/session')) stats.sessions++;
    if (phase === 'offline') return route.abort('internetdisconnected');
    if (path.endsWith('/readiness'))
      return route.fulfill({
        status: phase === 'ready' ? 200 : 503,
        json: { ...(phase === 'ready' ? ready : notReady), auth_mode: 'session' },
      });
    if (path.endsWith('/auth/session'))
      return route.fulfill(
        expired
          ? { status: 401, json: { error: { code: 'AUTH_REQUIRED', message: 'Session expired' } } }
          : {
              json: {
                mode: 'session',
                user: { id: (owner === 'alpha' ? 'a' : 'b').repeat(32), username: owner },
                csrf_token: owner + '-csrf',
              },
            },
      );
    if (path.endsWith('/capabilities')) {
      stats.capabilities++;
      return route.fulfill({
        json: {
          features: {},
          max_upload_bytes: 5242880,
          model_benchmark_status: 'not_measured',
          ocr_ready: true,
          gemini_model: serverModel,
          provider_mode: 'tesseract',
          supported_schemas: [],
          upload_media_types: ['image/png', 'image/jpeg', 'application/pdf'],
        } satisfies Capabilities,
      });
    }
    if (path.endsWith('/document-schemas')) return route.fulfill({ json: [] });
    if (path.endsWith('/insights')) return route.fulfill({ json: { documents: 1 } });
    if (path.endsWith('/history')) return route.fulfill({ json: { runs: [], events: [] } });
    if (path.endsWith('/documents')) {
      if (route.request().method() === 'POST') {
        stats.uploads++;
        stats.keys.push(route.request().headers()['idempotency-key']);
        if (failUpload) {
          failUpload = false;
          return route.abort('internetdisconnected');
        }
        return route.fulfill({ json: doc });
      }
      if (holdList) {
        const gate = holdList;
        holdList = null;
        await gate();
      }
      return route
        .fulfill({ json: { items: [doc], total: 1, offset: 0, limit: 10 } })
        .catch(() => {});
    }
    if (path.endsWith('/review')) {
      stats.reviews++;
      const body = route.request().postDataJSON();
      expect(route.request().headers()['x-csrf-token']).toBe(observedOwner + '-csrf');
      expect(body.run_id).toBe(doc.run.run_id);
      expect(body.expected_revision).toBe(doc.review!.revision);
      expect(body.expected_status).toBe('draft');
      const next = {
        ...doc,
        review: {
          ...doc.review!,
          revision: doc.review!.revision + 1,
          fields: body.fields,
          effective_data: { seller_name: body.fields.seller_name.reviewed_value },
        },
      };
      documents.set(observedOwner, next);
      return route.fulfill({ json: next });
    }
    if (path.endsWith(`/${observedOwner}-doc`)) return route.fulfill({ json: doc });
    return route.fulfill({
      status: 404,
      json: { error: { code: 'NOT_FOUND', message: 'Not found' } },
    });
  });
  return {
    stats,
    documents,
    setServerModel: (model: string | null) => {
      serverModel = model;
    },
    phase: (next: typeof phase) => {
      phase = next;
    },
    owner: (next: string) => {
      owner = next;
    },
    expire: () => {
      expired = true;
    },
    hold: (gate: () => Promise<void>) => {
      holdList = gate;
    },
  };
}

async function open(page: Page) {
  await openLibrary(page);
  await page.getByRole('button', { name: 'Mở tài liệu', exact: true }).click();
  await expect(page.getByLabel('Đơn vị bán hàng *')).toBeEnabled();
}
const status = (page: Page) => page.getByRole('status', { name: 'Trạng thái backend' });
async function installPausedClock(page: Page) {
  // Freeze before navigation; host/browser clock drift cannot put pauseAt in
  // the past, and no app timers exist while advancing to the fixed pause.
  await page.clock.install({ time: new Date('2030-01-01T00:00:00Z') });
  await page.clock.pauseAt(new Date('2030-01-01T00:01:00Z'));
}
async function initialStatus(page: Page, text: string) {
  await expect
    .poll(async () => {
      await page.clock.runFor(1);
      return status(page).textContent();
    })
    .toContain(text);
}
const stored = (page: Page) =>
  page.evaluate(() =>
    Object.fromEntries(
      Object.keys(localStorage)
        .filter((key) => key.startsWith('field-review:'))
        .map((key) => [key, localStorage.getItem(key)]),
    ),
  );

for (const width of [1280, 390])
  test(`disconnect/reconnect keeps null draft and never replays uploads/writes at ${width}px (HTTP doubles)`, async ({
    page,
    context,
  }) => {
    await page.setViewportSize({ width, height: 850 });
    const api = await backend(page);
    await installPausedClock(page);
    await page.goto('/');
    await initialStatus(page, 'Chưa sẵn sàng');
    const indicator = page.getByRole('banner').locator('.connection-indicator');
    await expect(indicator).toHaveAttribute('data-status', 'not_ready');
    await openWorkspace(page);
    await expect(page.getByRole('region', { name: 'Tài khoản hiện tại' })).toContainText('alpha');
    await page.getByLabel('PNG/JPG/PDF một trang').setInputFiles({
      name: 'synthetic.png',
      mimeType: 'image/png',
      buffer: Buffer.from('synthetic'),
    });
    const upload = page.getByRole('button', { name: 'Xử lý', exact: true });
    await expect(upload).toBeDisabled();
    api.phase('ready');
    await page.getByRole('button', { name: 'Thử lại', exact: true }).click();
    await page.clock.runFor(1000);
    await expect(status(page)).toContainText('Sẵn sàng —');
    await expect(upload).toBeEnabled();
    const capBefore = api.stats.capabilities;
    await upload.click();
    await expect(page.getByRole('alert')).toContainText('Mất kết nối khi tải tệp');
    expect(api.stats.uploads).toBe(1);
    await open(page);
    api.phase('offline');
    await context.setOffline(true);
    await page.evaluate(() => window.dispatchEvent(new Event('focus')));
    await expect(page.getByRole('status', { name: 'Xác minh phiên' })).toBeVisible();
    await expect(status(page)).toContainText('Đang kết nối lại');
    await expect(indicator).toHaveAttribute('data-status', 'reconnecting');
    const input = page.getByLabel('Đơn vị bán hàng *');
    await input.fill('');
    await expect(input).toBeEnabled();
    expect(JSON.stringify(await stored(page))).toContain('reviewed_value');
    expect(
      Object.keys(await stored(page)).every((key) =>
        key.startsWith('field-review:user:' + 'a'.repeat(32)),
      ),
    ).toBe(true);
    const before = api.stats.readiness;
    await page.clock.runFor(15000);
    await expect.poll(() => api.stats.readiness).toBe(before + 1);
    await page.clock.runFor(1000);
    await expect.poll(() => api.stats.readiness).toBe(before + 2);
    expect(api.stats.capabilities).toBe(capBefore);
    expect(api.stats.uploads).toBe(1);
    expect(api.stats.reviews).toBe(0);
    api.phase('not_ready');
    await context.setOffline(false);
    await page.getByRole('button', { name: 'Thử lại', exact: true }).click();
    await page.clock.runFor(1000);
    await expect(status(page)).toContainText('Chưa sẵn sàng');
    await expect(page.getByRole('button', { name: 'Xử lý', exact: true })).toBeDisabled();
    await expect(input).toHaveValue('');
    api.phase('ready');
    await page.getByRole('button', { name: 'Thử lại', exact: true }).click();
    await page.clock.runFor(1000);
    await expect(status(page)).toContainText('Sẵn sàng —');
    expect(api.stats.capabilities).toBeGreaterThan(capBefore);
    await page.clock.runFor(5000);
    expect(api.stats.reviews).toBe(0);
    expect(api.stats.uploads).toBe(1);
    await expect(input).toHaveValue('');
    await page.getByRole('button', { name: 'Lưu nháp', exact: true }).click();
    await expect.poll(() => api.stats.reviews).toBe(1);
    expect(api.documents.get('alpha')!.review!.fields.seller_name).toEqual({
      is_reviewed: true,
      reviewed_value: null,
    });
    await expect(page.getByText('Đã lưu nháp trên máy chủ.', { exact: true })).toBeVisible();
    await page.getByRole('button', { name: 'Xử lý', exact: true }).click();
    await expect.poll(() => api.stats.uploads).toBe(2);
    expect(api.stats.keys[1]).toBe(api.stats.keys[0]);
    await expect(status(page)).toHaveAttribute('aria-live', 'polite');
    expect(api.stats.readiness - before).toBeLessThanOrEqual(5);
  });

test('late owner response cannot repopulate workspace; verified 401 clears only current owner (HTTP doubles)', async ({
  page,
}) => {
  const api = await backend(page);
  api.phase('ready');
  await page.goto('/');
  await expect(status(page)).toContainText('Sẵn sàng —');
  await openWorkspace(page);
  await open(page);
  await page.getByLabel('Đơn vị bán hàng *').fill('Alpha private pending');
  await expect
    .poll(async () => JSON.stringify(await stored(page)))
    .toContain('Alpha private pending');
  let release!: () => void;
  let started!: () => void;
  const held = new Promise<void>((resolve) => {
    release = resolve;
  });
  const observed = new Promise<void>((resolve) => {
    started = resolve;
  });
  api.hold(async () => {
    started();
    await held;
  });
  await page.reload();
  await openLibrary(page);
  await expect
    .poll(async () => JSON.stringify(await stored(page)))
    .toContain('Alpha private pending');
  await observed;
  api.owner('beta');
  await page.evaluate(() => window.dispatchEvent(new Event('focus')));
  await expect(page.getByRole('region', { name: 'Tài khoản hiện tại' })).toContainText('beta');
  release();
  await openLibrary(page);
  await expect(page.getByRole('row', { name: /beta-synthetic.png/ })).toBeVisible();
  await expect(page.getByRole('row', { name: /alpha-synthetic.png/ })).toHaveCount(0);
  expect(Object.keys(await stored(page)).some((key) => key.includes('a'.repeat(32)))).toBe(false);
  await page.getByRole('button', { name: 'Mở tài liệu' }).click();
  await page.getByLabel('Đơn vị bán hàng *').fill('Beta private pending');
  api.expire();
  await page.evaluate(() => window.dispatchEvent(new Event('focus')));
  await expect(page.getByRole('button', { name: 'Đăng nhập', exact: true })).toBeVisible();
  await expect(page.getByLabel('Đơn vị bán hàng *')).toHaveCount(0);
  expect(Object.keys(await stored(page))).toHaveLength(0);
});

test('cancel delayed confirm/export on disconnect; require explicit reload and download (HTTP doubles)', async ({
  page,
}) => {
  const api = await backend(page);
  api.phase('ready');
  let finishConfirm!: () => void;
  let finishExport!: () => void;
  let confirms = 0;
  let exports = 0;
  let downloads = 0;
  page.on('download', () => {
    downloads++;
  });
  await page.route('**/api/v1/documents/*/confirm', async (route) => {
    confirms++;
    const doc = api.documents.get('alpha')!;
    expect(route.request().postDataJSON()).toEqual({
      run_id: doc.run.run_id,
      expected_revision: doc.review!.revision,
    });
    const confirmed = { ...doc, review: { ...doc.review!, review_status: 'confirmed' as const } };
    api.documents.set('alpha', confirmed); // Server committed; ACK is deliberately held.
    await new Promise<void>((resolve) => {
      finishConfirm = resolve;
    });
    await route.fulfill({ json: confirmed }).catch(() => {});
  });
  await page.route('**/api/v1/documents/*/export?*', async (route) => {
    exports++;
    const doc = api.documents.get('alpha')!;
    expect(new URL(route.request().url()).searchParams.get('revision')).toBe(
      String(doc.review!.revision),
    );
    if (exports === 1)
      await new Promise<void>((resolve) => {
        finishExport = resolve;
      });
    await route
      .fulfill({ json: { revision: doc.review!.revision, data: doc.review!.effective_data } })
      .catch(() => {});
  });
  await installPausedClock(page);
  await page.goto('/');
  await initialStatus(page, 'Sẵn sàng —');
  await openWorkspace(page);
  await open(page);
  await page.getByRole('button', { name: 'Xác nhận bản lưu', exact: true }).click();
  await expect.poll(() => !!finishConfirm).toBe(true);
  async function disconnect() {
    api.phase('offline');
    await page.evaluate(() => window.dispatchEvent(new Event('focus')));
    await expect(status(page)).toContainText('Đang kết nối lại');
  }
  async function reconnect() {
    api.phase('ready');
    await page.getByRole('button', { name: 'Thử lại', exact: true }).click();
    await page.clock.runFor(1000);
    await expect(status(page)).toContainText('Sẵn sàng —');
  }
  await disconnect();
  await reconnect();
  finishConfirm();
  await page.clock.runFor(1000);
  expect(confirms).toBe(1);
  const download = page.getByRole('button', { name: 'Xuất JSON đã xác nhận', exact: true });
  await expect(download).toBeDisabled();
  await page.getByRole('button', { name: 'Tải bản mới nhất', exact: true }).click();
  await expect(download).toBeEnabled();
  await download.click();
  await expect.poll(() => !!finishExport).toBe(true);
  await disconnect();
  await reconnect();
  finishExport();
  await page.clock.runFor(1000);
  expect(exports).toBe(1);
  expect(downloads).toBe(0);
  const received = page.waitForEvent('download');
  await download.click();
  await received;
  expect(exports).toBe(2);
  expect(downloads).toBe(1);
});

for (const failure of ['not_ready', 'offline'] as const)
  test(`intro readiness follows ready to ${failure} and recovery without stale green (HTTP doubles)`, async ({
    page,
  }) => {
    const api = await backend(page);
    api.phase('ready');
    await installPausedClock(page);
    await page.goto('/');
    await initialStatus(page, 'Sẵn sàng');
    await openIntroduction(page);
    const pill = page.locator('.intro-status .status-pill');
    await expect(pill).toHaveText('OCR sẵn sàng');
    await expect(pill).toHaveClass(/tone-success/);
    const capabilityReads = api.stats.capabilities;
    api.phase(failure);
    await page.clock.runFor(15001);
    await initialStatus(page, failure === 'not_ready' ? 'Chưa sẵn sàng' : 'Đang kết nối lại');
    await expect(pill).toHaveText(
      failure === 'not_ready' ? 'OCR chưa sẵn sàng' : 'Đang kết nối lại OCR',
    );
    await expect(pill).toHaveClass(/tone-warning/);
    await expect(page.locator('footer')).toContainText(
      failure === 'not_ready' ? 'OCR thật: chưa sẵn sàng' : 'OCR thật: đang kết nối lại',
    );
    // The cached capabilities remain true: the fix must use live status, not clear metadata.
    await expect(page.locator('.intro-status')).not.toContainText(/provider|tesseract/i);
    expect(api.stats.capabilities).toBe(capabilityReads);
    expect(api.stats.uploads).toBe(0);
    expect(api.stats.reviews).toBe(0);
    api.phase('ready');
    await page.clock.runFor(30001);
    await initialStatus(page, 'Sẵn sàng');
    await expect(pill).toHaveText('OCR sẵn sàng');
    await expect(pill).toHaveClass(/tone-success/);
    await expect(page.locator('footer')).toContainText('OCR thật: sẵn sàng');
    expect(api.stats.uploads).toBe(0);
    expect(api.stats.reviews).toBe(0);
  });

test('Server loss keeps the selected file for manual Local processing (HTTP doubles)', async ({
  page,
}) => {
  const api = await backend(page);
  api.phase('ready');
  api.setServerModel('gemini-test');
  await installPausedClock(page);
  await page.goto('/');
  await initialStatus(page, 'Sẵn sàng');
  await openWorkspace(page);
  const local = page.getByRole('radio', { name: 'Local' });
  const server = page.getByRole('radio', { name: 'Server' });
  const submit = page.getByRole('button', { name: 'Xử lý', exact: true });
  await local.click();
  await server.click();
  await page.getByLabel('PNG/JPG/PDF một trang').setInputFiles({
    name: 'synthetic.png',
    mimeType: 'image/png',
    buffer: Buffer.from('synthetic'),
  });
  await expect(submit).toBeEnabled();
  api.phase('not_ready');
  await page.clock.runFor(15001);
  await initialStatus(page, 'Chưa sẵn sàng');
  api.setServerModel(null);
  api.phase('ready');
  await page.clock.runFor(30001);
  await initialStatus(page, 'Sẵn sàng');
  await expect(server).toBeChecked();
  await expect(server).toBeDisabled();
  await expect(submit).toBeDisabled();
  await expect(page.getByText(/Bạn có thể chọn Local/)).toBeVisible();
  await local.click();
  await expect(submit).toBeEnabled();
  expect(api.stats.uploads).toBe(0);
  const upload = page.waitForRequest(
    (request) =>
      request.method() === 'POST' && new URL(request.url()).pathname.endsWith('/documents'),
  );
  await submit.click();
  const request = await upload;
  expect(request.postDataBuffer()).toEqual(Buffer.from('synthetic'));
  expect(request.url()).not.toMatch(/provider=gemini|send_to_google/);
  await expect.poll(() => api.stats.uploads).toBe(1);
});
