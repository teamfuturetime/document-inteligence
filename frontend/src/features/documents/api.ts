import type { components } from '../../lib/api.generated';
import { assertCurrentSession, getSessionSnapshot, sessionFetch } from '../../lib/session';
import { readAPIError } from './apiError';
import { downloadFile } from './download';
import { exportFilename } from './exportFormats';
import type { ExportFormat } from './exportFormats';

export { APIError } from './apiError';

export type DocumentDetail = components['schemas']['DocumentDetail'];
export type DocumentList = components['schemas']['DocumentList'];
export type DocumentHistory = components['schemas']['DocumentHistory'];
export type ProductSchema = components['schemas']['ProductSchema'];
export type ProductInsights = components['schemas']['ProductInsights'];
export type ReviewRequest = components['schemas']['ReviewRequest'];
export type ProductFieldId = components['schemas']['FieldDefinition']['field_id'];

export async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  options.signal?.throwIfAborted();
  const { revision, requestEpoch } = getSessionSnapshot();
  const response = await sessionFetch(`/api/v1${path}`, options);
  if (!response.ok) {
    const error = await readAPIError(
      response,
      'NETWORK_ERROR',
      `Yêu cầu thất bại (HTTP ${response.status}).`,
    );
    options.signal?.throwIfAborted();
    if (response.status !== 401) assertCurrentSession(revision, requestEpoch);
    throw error;
  }
  const result = (await response.json()) as T;
  options.signal?.throwIfAborted();
  assertCurrentSession(revision, requestEpoch);
  return result;
}

export function jsonRequest<T>(
  path: string,
  method: string,
  body: unknown,
  signal?: AbortSignal,
): Promise<T> {
  return request(path, {
    signal,
    method,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
}

export async function downloadExport(
  document: DocumentDetail,
  signal?: AbortSignal,
  format: ExportFormat = 'json',
): Promise<void> {
  signal?.throwIfAborted();
  if (!document.review) throw new Error('Chưa có bản review.');
  const filename = exportFilename(document.document_id, document.review.revision, format);
  const query = new URLSearchParams({
    run_id: document.run.run_id,
    revision: String(document.review.revision),
  });
  const endpoint = format === 'json' ? '/export' : `/export/${format}`;
  return downloadFile(`/documents/${document.document_id}${endpoint}?${query}`, filename, signal);
}

export const statusLabels: Record<string, string> = {
  queued: 'Đang chờ',
  running: 'Đang nhận dạng',
  succeeded: 'Đã xử lý',
  failed: 'Xử lý lỗi',
  unavailable: 'OCR chưa sẵn sàng',
  draft: 'Bản nháp',
  confirmed: 'Đã xác nhận',
};
