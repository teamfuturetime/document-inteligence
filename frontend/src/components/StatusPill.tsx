import type { ReactNode } from 'react';
export type StatusTone = 'neutral' | 'info' | 'success' | 'warning' | 'danger';
export function StatusPill({
  children,
  tone = 'neutral',
}: {
  children: ReactNode;
  tone?: StatusTone;
}) {
  return <span className={`status-pill tone-${tone}`}>{children}</span>;
}

export function statusTone(status: string | null | undefined): StatusTone {
  if (status === 'succeeded' || status === 'confirmed') return 'success';
  if (status === 'failed') return 'danger';
  if (status === 'queued' || status === 'unavailable') return 'warning';
  if (status === 'running') return 'info';
  return 'neutral';
}
