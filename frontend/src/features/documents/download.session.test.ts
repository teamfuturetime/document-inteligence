import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  getSessionSnapshot,
  login,
  logout,
  refreshSession,
  subscribeSession,
} from '../../lib/session';
import { downloadFile } from './download';

const alpha = {
  mode: 'session',
  user: { id: 'a'.repeat(32), username: 'alpha' },
  csrf_token: 'csrf-a',
};
const beta = {
  mode: 'session',
  user: { id: 'b'.repeat(32), username: 'beta' },
  csrf_token: 'csrf-b',
};

function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((done) => (resolve = done));
  return { promise, resolve };
}

beforeEach(async () => {
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => Response.json(alpha)),
  );
  await refreshSession();
  vi.stubGlobal('URL', {
    createObjectURL: vi.fn(() => 'blob:session-131'),
    revokeObjectURL: vi.fn(),
  });
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
  vi.useFakeTimers();
});
afterEach(() => {
  vi.runOnlyPendingTimers();
  vi.useRealTimers();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe('Download cancellation and session isolation', () => {
  it('does not fetch an already aborted request', async () => {
    const fetch = vi.fn();
    vi.stubGlobal('fetch', fetch);
    await expect(downloadFile('/export', 'file.json', AbortSignal.abort())).rejects.toMatchObject({
      name: 'AbortError',
    });
    expect(fetch).not.toHaveBeenCalled();
  });

  it('actively aborts the transport while headers are pending', async () => {
    const controller = new AbortController();
    const headers = deferred<Response>();
    let transport!: AbortSignal;
    vi.stubGlobal(
      'fetch',
      vi.fn((_path, options: RequestInit) => {
        transport = options.signal!;
        return headers.promise;
      }),
    );
    const pending = downloadFile('/export', 'file.json', controller.signal);
    controller.abort();
    expect(transport.aborted).toBe(true);
    headers.resolve(new Response('{}'));
    await expect(pending).rejects.toMatchObject({ name: 'AbortError' });
    expect(URL.createObjectURL).not.toHaveBeenCalled();
  });

  it.each(['abort', 'logout', 'switch', 'verify', 'reconnect'])(
    'rejects late Blob delivery after %s and never replays it',
    async (interruption) => {
      const body = deferred<Blob>();
      const entered = deferred<void>();
      const controller = new AbortController();
      let transport!: AbortSignal;
      let exports = 0;
      const fetch = vi.fn(async (path: string, options?: RequestInit) => {
        if (path.endsWith('/auth/logout')) return new Response('{}');
        if (path.endsWith('/auth/login')) return Response.json(beta);
        if (path.endsWith('/auth/session')) return Response.json(alpha);
        exports++;
        if (exports > 1) return new Response('{}');
        transport = options!.signal!;
        return {
          ok: true,
          status: 200,
          blob: () => {
            entered.resolve();
            return body.promise;
          },
        } as Response;
      });
      vi.stubGlobal('fetch', fetch);
      const pending = downloadFile('/export', 'file.json', controller.signal);
      await entered.promise;
      if (interruption === 'abort') controller.abort();
      else if (interruption === 'logout') await logout();
      else if (interruption === 'switch') await login('beta', 'synthetic-password');
      else if (interruption === 'reconnect') {
        fetch.mockRejectedValueOnce(new TypeError('offline'));
        await refreshSession();
        expect(getSessionSnapshot().uncertain).toBe(true);
        await refreshSession();
      } else await refreshSession(); // Same owner still invalidates the previous request epoch.
      expect(transport.aborted).toBe(true);
      body.resolve(new Blob(['old private data']));
      await expect(pending).rejects.toMatchObject({ name: 'AbortError' });
      expect(URL.createObjectURL).not.toHaveBeenCalled();
      expect(HTMLAnchorElement.prototype.click).not.toHaveBeenCalled();
      expect(exports).toBe(1);
      // A new explicit attempt succeeds only after verification/login, never by replay.
      await refreshSession();
      await downloadFile('/export', 'file.json');
      expect(exports).toBe(2);
      expect(HTMLAnchorElement.prototype.click).toHaveBeenCalledOnce();
    },
  );

  it('publishes HTTP401 without saving an error envelope as a file', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () =>
        Response.json(
          {
            error: {
              code: 'AUTH_REQUIRED',
              message: 'Phiên đã hết hạn.',
              request_id: 'request-401',
            },
          },
          { status: 401 },
        ),
      ),
    );
    await expect(downloadFile('/export', 'file.json')).rejects.toMatchObject({
      status: 401,
      code: 'AUTH_REQUIRED',
      requestId: 'request-401',
    });
    expect(getSessionSnapshot().session?.user).toBeNull();
    expect(URL.createObjectURL).not.toHaveBeenCalled();
  });

  it('preserves a streaming HTTP401 envelope attached to the transport AbortSignal', async () => {
    const headers = deferred<void>();
    let body!: ReadableStreamDefaultController<Uint8Array>;
    let transport!: AbortSignal;
    const fetch = vi.fn(async (_path: string, options: RequestInit) => {
      transport = options.signal!;
      const stream = new ReadableStream<Uint8Array>({
        start(controller) {
          body = controller;
          transport.addEventListener('abort', () => controller.error(transport.reason), {
            once: true,
          });
        },
      });
      headers.resolve();
      return new Response(stream, { status: 401 });
    });
    vi.stubGlobal('fetch', fetch);
    const pending = downloadFile('/export', 'file.json');
    const outcome = pending.catch((error: unknown) => error);
    await headers.promise;
    // Let sessionFetch process the headers before the remaining body arrives.
    await Promise.resolve();
    expect(getSessionSnapshot().session?.user).toBeNull();
    if (!transport.aborted) {
      body.enqueue(new TextEncoder().encode('{"error":{"code":"AUTH_REQUIRED",'));
      body.enqueue(
        new TextEncoder().encode('"message":"Phiên đã hết hạn.","request_id":"streaming-401"}}'),
      );
      body.close();
    }
    expect(await outcome).toMatchObject({
      status: 401,
      code: 'AUTH_REQUIRED',
      requestId: 'streaming-401',
    });
    expect(getSessionSnapshot().session?.user).toBeNull();
    expect(fetch).toHaveBeenCalledOnce();
    expect(URL.createObjectURL).not.toHaveBeenCalled();
    expect(HTMLAnchorElement.prototype.click).not.toHaveBeenCalled();
  });

  it('unsubscribes after completion while URL cleanup still runs', async () => {
    let transport!: AbortSignal;
    vi.stubGlobal(
      'fetch',
      vi.fn(async (_path, options: RequestInit) => {
        transport = options.signal!;
        return new Response('{}');
      }),
    );
    await downloadFile('/export', 'file.json');
    const completedTransport = transport;
    await refreshSession();
    expect(completedTransport.aborted).toBe(false);
    await vi.advanceTimersByTimeAsync(1000);
    expect(URL.revokeObjectURL).toHaveBeenCalledExactlyOnceWith('blob:session-131');
  });

  it.each(['abort', 'logout', 'switch', 'verify', 'reconnect'])(
    'still cancels a streaming 401 body after a separate %s without replay',
    async (interruption) => {
      const expired = deferred<void>();
      const unsubscribe = subscribeSession(() => {
        if (getSessionSnapshot().session?.user === null) expired.resolve();
      });
      const controller = new AbortController();
      let transport!: AbortSignal;
      let exports = 0;
      const fetch = vi.fn(async (path: string, options?: RequestInit) => {
        if (path.endsWith('/auth/logout')) return new Response('{}');
        if (path.endsWith('/auth/login')) return Response.json(beta);
        if (path.endsWith('/auth/session')) return Response.json(alpha);
        exports++;
        transport = options!.signal!;
        return new Response(
          new ReadableStream<Uint8Array>({
            start(body) {
              body.enqueue(new TextEncoder().encode('{"error":'));
              transport.addEventListener('abort', () => body.error(transport.reason), {
                once: true,
              });
            },
          }),
          { status: 401 },
        );
      });
      vi.stubGlobal('fetch', fetch);
      const pending = downloadFile('/export', 'file.json', controller.signal);
      const outcome = pending.catch((error: unknown) => error);
      try {
        await expired.promise;
        expect(transport.aborted).toBe(false);
        if (interruption === 'abort') controller.abort();
        else if (interruption === 'logout') await logout();
        else if (interruption === 'switch') await login('beta', 'synthetic-password');
        else if (interruption === 'reconnect') {
          fetch.mockRejectedValueOnce(new TypeError('offline'));
          await refreshSession();
          await refreshSession();
        } else await refreshSession();
        expect(await outcome).toMatchObject({ name: 'AbortError' });
        expect(transport.aborted).toBe(true);
        expect(exports).toBe(1);
        expect(URL.createObjectURL).not.toHaveBeenCalled();
        expect(HTMLAnchorElement.prototype.click).not.toHaveBeenCalled();
      } finally {
        unsubscribe();
      }
    },
  );
});
