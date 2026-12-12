import { expect, test } from '@playwright/test';
import { createServer, request as proxyRequest, type ServerResponse } from 'node:http';

// Synthetic HTTP server, but native Chromium fetch/body/AbortSignal behavior.
// Headers and body are released separately; route.fulfill would buffer the body.
test('streaming 401 preserves diagnostics after immediate expiry and never downloads', async ({
  page,
}) => {
  let response!: ServerResponse;
  let exports = 0;
  const server = createServer((request, reply) => {
    if (request.url === '/api/v1/auth/session') {
      reply.setHeader('Content-Type', 'application/json');
      reply.end(
        JSON.stringify({
          mode: 'session',
          user: { id: 'a'.repeat(32), username: 'synthetic-alpha' },
          csrf_token: 'synthetic-csrf',
        }),
      );
    } else if (request.url === '/api/v1/streaming-export') {
      exports++;
      response = reply;
      reply.setHeader('Content-Type', 'application/json');
      reply.writeHead(401);
      reply.flushHeaders();
      reply.write('{"error":{"code":"AUTH_REQUIRED",');
    } else if (request.url === '/stream-test') {
      reply.setHeader('Content-Type', 'text/html');
      reply.end('<!doctype html><title>Stream test</title>');
    } else {
      // Serve Vite modules through the same origin as the real streaming response.
      const proxy = proxyRequest(`http://127.0.0.1:15173${request.url}`, (source) => {
        reply.writeHead(source.statusCode!, source.headers);
        source.pipe(reply);
      });
      proxy.on('error', () => reply.destroy());
      request.pipe(proxy);
    }
  });
  await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));
  const address = server.address();
  if (!address || typeof address === 'string') throw new Error('Missing loopback server port');
  let downloads = 0;
  page.on('download', () => downloads++);
  try {
    // An empty page avoids mounting the app's session watcher.
    await page.goto(`http://127.0.0.1:${address.port}/stream-test`);
    const pending = page.evaluate(async () => {
      const sessionPath = '/src/lib/session.ts';
      const downloadPath = '/src/features/documents/download.ts';
      const session = await import(sessionPath);
      const { downloadFile } = await import(downloadPath);
      await session.refreshSession();
      try {
        await downloadFile('/streaming-export', 'synthetic.json');
        return { downloaded: true };
      } catch (error) {
        const failure = error as { status: number; code: string; requestId?: string };
        return {
          status: failure.status,
          code: failure.code,
          requestId: failure.requestId,
          anonymous: session.getSessionSnapshot().session?.user === null,
        };
      }
    });
    await expect
      .poll(() =>
        page.evaluate(async () => {
          const sessionPath = '/src/lib/session.ts';
          const session = await import(sessionPath);
          return session.getSessionSnapshot().session?.user === null;
        }),
      )
      .toBe(true);
    expect(exports).toBe(1);
    // The anonymous state must be visible while the error body is incomplete.
    response.end('"message":"Session expired","request_id":"browser-stream-401"}}');
    expect(await pending).toEqual({
      status: 401,
      code: 'AUTH_REQUIRED',
      requestId: 'browser-stream-401',
      anonymous: true,
    });
    expect(downloads).toBe(0);
    expect(exports).toBe(1);
  } finally {
    server.closeAllConnections();
    await new Promise<void>((resolve) => server.close(() => resolve()));
  }
});
