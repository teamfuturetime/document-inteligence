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
