import type { ReactNode } from 'react';

export type StatusTone = 'neutral' | 'info' | 'success' | 'warning' | 'danger';

export function StatusPill({
  children,
  tone = 'neutral',
  dot = false,
  className = '',
}: {
  children: ReactNode;
  tone?: StatusTone;
  dot?: boolean;
  className?: string;
}) {
  const classes = ['status-pill', `tone-${tone}`, className].filter(Boolean).join(' ');
  return (
    <span className={classes}>
      {dot && <span className="status-dot" aria-hidden="true" />}
      {children}
    </span>
  );
}

export function statusTone(status: string | null | undefined): StatusTone {
  if (status === 'succeeded' || status === 'confirmed') return 'success';
  if (status === 'failed') return 'danger';
  if (status === 'queued' || status === 'unavailable') return 'warning';
  if (status === 'running') return 'info';
  return 'neutral';
}
