import type { components } from './api.generated';
import { clearReviewDrafts } from './reviewDrafts';

export type SessionState = components['schemas']['SessionState'];
type Snapshot = {
  session: SessionState | null;
  error: string;
  revision: number;
  uncertain: boolean;
  requestEpoch: number;
};
let snapshot: Snapshot = {
  session: null,
  error: '',
  revision: 0,
  uncertain: false,
  requestEpoch: 0,
};
let refreshSequence = 0;
let mutationSequence = 0;
let pendingMutation: number | null = null;
let draftIdentity: string | null = null;
const listeners = new Set<() => void>();
let channel: BroadcastChannel | undefined;

export const getSessionSnapshot = () => snapshot;
export function subscribeSession(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

function publish(session: SessionState | null, error = '') {
  // A failed lookup is unknown, not proof of logout. Keep only namespaced recovery
  // until a verified anonymous/different identity or cross-tab invalidation arrives.
  if (session) {
    const nextIdentity = session.mode === 'local' ? 'local' : (session.user?.id ?? null);
    if (draftIdentity && draftIdentity !== nextIdentity) clearReviewDrafts(draftIdentity);
    draftIdentity = nextIdentity;
  }
  const previous = snapshot.session;
  const changed =
    previous?.mode !== session?.mode ||
    previous?.user?.id !== session?.user?.id ||
    previous?.csrf_token !== session?.csrf_token;
  snapshot = {
    session,
    error,
    revision: snapshot.revision + Number(changed),
    uncertain: false,
    requestEpoch: snapshot.requestEpoch,
  };
  listeners.forEach((listener) => listener());
}

async function sessionResponse(response: Response): Promise<SessionState> {
  if (!response.ok) {
    const payload = await response.json().catch(() => null);
    throw new Error(payload?.error?.message ?? 'Không kiểm tra được phiên đăng nhập.');
  }
  return response.json() as Promise<SessionState>;
}

export async function refreshSession(signal?: AbortSignal): Promise<boolean> {
  const sequence = ++refreshSequence;
  const mutation = mutationSequence;
  const isCurrent = () =>
    sequence === refreshSequence && mutation === mutationSequence && pendingMutation === null;
  const requestSignal = AbortSignal.any([...(signal ? [signal] : []), AbortSignal.timeout(8000)]);
  if (
    pendingMutation === null &&
    !snapshot.uncertain &&
    (snapshot.session?.mode === 'local' || snapshot.session?.user)
  ) {
    // Keep the editor identity stable, but invalidate protected requests from
    // before this observation, even if verification returns the same owner.
    snapshot = { ...snapshot, uncertain: true, requestEpoch: snapshot.requestEpoch + 1 };
    listeners.forEach((listener) => listener());
  }
  try {
    const response = await fetch('/api/v1/auth/session', {
      credentials: 'same-origin',
      cache: 'no-store',
      signal: requestSignal,
    });
    requestSignal.throwIfAborted();
    if (response.status === 401 && isCurrent() && !signal?.aborted) {
      publish(
        { mode: 'session', user: null, csrf_token: null },
        'Phiên đã hết hạn. Vui lòng đăng nhập lại.',
      );
      return true;
    }
    const state = await sessionResponse(response);
    requestSignal.throwIfAborted();
    if (isCurrent() && !signal?.aborted) {
      publish(state);
      return true;
    }
  } catch {
    if (isCurrent() && !signal?.aborted) {
      const error = 'Không kiểm tra được phiên. Hãy thử lại.';
      if (snapshot.session?.mode === 'local' || snapshot.session?.user) {
        // Offline is not a verified logout. Keep the mounted editor and owner
        // namespace, but block requests until identity has been verified again.
        snapshot = { ...snapshot, uncertain: true, error };
        listeners.forEach((listener) => listener());
      } else publish(null, error);
    }
  }
  return false;
}

function invalidateSessionRequests() {
  ++refreshSequence;
  ++mutationSequence;
  pendingMutation = null;
}

function beginMutation() {
  ++refreshSequence;
  pendingMutation = ++mutationSequence;
  return pendingMutation;
}

function finishMutation(sequence: number) {
  if (sequence !== mutationSequence) return;
  pendingMutation = null;
  // Discard observations started during the mutation, even if their bodies arrive later.
  ++refreshSequence;
}

function notifyOtherTabs() {
  channel?.postMessage('session-changed'); // No identity, credentials or document data in storage.
}

export function watchSession() {
  const controller = new AbortController();
  let refreshing = false;
  let revalidationQueued = false;
  let watcherChannel: BroadcastChannel | undefined;
  const refresh = () => {
    if (controller.signal.aborted || refreshing) return;
    revalidationQueued = false;
    refreshing = true;
    void refreshSession(controller.signal).finally(() => {
      refreshing = false;
      // Notifications invalidate the current observation. Coalesce them into
      // one trailing lookup, even in a hidden tab with no readiness wakeup.
      if (revalidationQueued) refresh();
    });
  };
  const visible = () => {
    if (document.visibilityState === 'visible') refresh();
  };
  window.addEventListener('focus', refresh);
  window.addEventListener('pageshow', refresh);
  document.addEventListener('visibilitychange', visible);
  if (typeof BroadcastChannel !== 'undefined') {
    watcherChannel = new BroadcastChannel('docintel-session');
    channel = watcherChannel;
    watcherChannel.onmessage = () => {
      if (controller.signal.aborted) return;
      invalidateSessionRequests();
      if (draftIdentity) clearReviewDrafts(draftIdentity);
      draftIdentity = null;
      publish(null);
      revalidationQueued = true;
      refresh();
    };
  }
  return () => {
    controller.abort();
    window.removeEventListener('focus', refresh);
    window.removeEventListener('pageshow', refresh);
    document.removeEventListener('visibilitychange', visible);
    watcherChannel?.close();
    if (channel === watcherChannel) channel = undefined;
  };
}

export async function login(username: string, password: string) {
  const sequence = beginMutation();
  try {
    const state = await sessionResponse(
      await fetch('/api/v1/auth/login', {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'docintel' },
        body: JSON.stringify({ username, password }),
      }),
    );
    if (sequence !== mutationSequence) throw new Error('Phiên đã thay đổi. Hãy đăng nhập lại.');
    publish(state);
    notifyOtherTabs();
  } finally {
    finishMutation(sequence);
  }
}

export function assertCurrentSession(revision: number, requestEpoch = snapshot.requestEpoch) {
  if (
    revision !== snapshot.revision ||
    requestEpoch !== snapshot.requestEpoch ||
    snapshot.uncertain
  ) {
    throw new DOMException('Phiên đã thay đổi; thao tác cũ đã dừng.', 'AbortError');
  }
}

export async function sessionFetch(
  path: string,
  options: RequestInit = {},
  beforeUnauthorizedPublish?: () => void,
) {
  const { revision, requestEpoch } = snapshot;
  options.signal?.throwIfAborted();
  assertCurrentSession(revision, requestEpoch);
  const headers = new Headers(options.headers);
  const method = (options.method ?? 'GET').toUpperCase();
  const csrf = snapshot.session?.csrf_token;
  if (csrf && !['GET', 'HEAD', 'OPTIONS'].includes(method)) headers.set('X-CSRF-Token', csrf);
  const response = await fetch(path, { ...options, headers, credentials: 'same-origin' });
  options.signal?.throwIfAborted();
  // A verified 401 for this identity remains authoritative while a concurrent
  // lookup is uncertain. A previous identity's 401 must never expire a new one.
  if (revision !== snapshot.revision) assertCurrentSession(revision, requestEpoch);
  if (response.status === 401) {
    invalidateSessionRequests();
    try {
      // The accepted current-identity 401 may still have a streaming error body.
      // Let its caller distinguish this publication from unrelated invalidations.
      beforeUnauthorizedPublish?.();
    } finally {
      publish(
        { mode: 'session', user: null, csrf_token: null },
        'Phiên đã hết hạn. Vui lòng đăng nhập lại.',
      );
      notifyOtherTabs();
    }
  } else {
    assertCurrentSession(revision, requestEpoch);
    if (response.status === 403 && snapshot.session?.mode === 'session') {
      // A cookie may have changed in another tab. Never replay the failed write.
      void refreshSession();
    }
  }
  return response;
}

export async function logout() {
  const sequence = beginMutation();
  try {
    const response = await sessionFetch('/api/v1/auth/logout', { method: 'POST' });
    if (!response.ok) throw new Error('Chưa đăng xuất được. Hãy thử lại.');
    if (sequence !== mutationSequence) throw new Error('Phiên đã thay đổi. Hãy kiểm tra lại.');
    publish({ mode: 'session', user: null, csrf_token: null });
    notifyOtherTabs();
  } finally {
    finishMutation(sequence);
  }
}
