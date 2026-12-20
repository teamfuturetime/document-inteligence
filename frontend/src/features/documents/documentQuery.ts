import { statusLabels } from './api';
export const PAGE_SIZE = 10;
export const statusOptions = [
  { value: '', label: 'Tất cả' },
  ...['queued', 'running', 'succeeded', 'failed', 'unavailable'].map((value) => ({
    value,
    label: statusLabels[value],
  })),
];

export function filenameKey(value: string) {
  return value
    .normalize('NFD')
    .toLowerCase()
    .replace(/\p{M}/gu, '')
    .replaceAll('đ', 'd')
    .replace(/[\s_-]+/g, ' ')
    .trim();
}
