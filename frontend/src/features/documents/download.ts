import {
  assertCurrentSession,
  getSessionSnapshot,
  sessionFetch,
  subscribeSession,
} from '../../lib/session';
import { readAPIError } from './apiError';

/** Download complete server bytes; never turn an error response into an attachment. */
export async function downloadFile(path: string, filename: string, signal?: AbortSignal) {
  signal?.throwIfAborted();
  if (!/^[A-Za-z0-9][A-Za-z0-9._-]*$/.test(filename))
    throw new Error('Tên tệp tải xuống không hợp lệ.');
  const { revision, requestEpoch } = getSessionSnapshot();
  const sessionController = new AbortController();
  const requestSignal = AbortSignal.any([sessionController.signal, ...(signal ? [signal] : [])]);
  let ownUnauthorizedPublication = false;
  const unsubscribe = subscribeSession(() => {
    if (ownUnauthorizedPublication) {
      // Keep only this rejected response's error stream readable. Session expiry
      // is still published immediately; any later session change aborts normally.
      ownUnauthorizedPublication = false;
      return;
    }
    const current = getSessionSnapshot();
    if (current.revision !== revision || current.requestEpoch !== requestEpoch || current.uncertain)
      sessionController.abort();
  });
  try {
    const response = await sessionFetch(`/api/v1${path}`, { signal: requestSignal }, () => {
      ownUnauthorizedPublication = true;
    });
    if (!response.ok) {
      const error = await readAPIError(response, 'EXPORT_FAILED', 'Không xuất được tệp.');
      requestSignal.throwIfAborted();
      // sessionFetch publishes an authoritative 401 itself; preserve that API error.
      if (response.status !== 401) {
        assertCurrentSession(revision, requestEpoch);
      }
      throw error;
    }
    const blob = await response.blob();
    requestSignal.throwIfAborted();
    assertCurrentSession(revision, requestEpoch);
    const anchor = document.createElement('a');
    const url = URL.createObjectURL(blob);
    try {
      anchor.href = url;
      // Use the canonical name supplied by the request, never an uploaded filename
      // or an untrusted Content-Disposition path, extension or revision override.
      anchor.download = filename;
      document.body.append(anchor);
      anchor.click();
    } finally {
      anchor.remove();
      // Allow the browser to acquire the download before releasing its object URL.
      // The timer also runs when the initiating component has already unmounted.
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    }
  } finally {
    unsubscribe();
  }
}
