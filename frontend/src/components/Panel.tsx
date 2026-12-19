import type { HTMLAttributes } from 'react';

export function Panel({
  className = '',
  elevated = false,
  ...props
}: HTMLAttributes<HTMLElement> & { elevated?: boolean }) {
  const classes = ['ui-panel', elevated ? 'ui-panel-elevated' : '', className]
    .filter(Boolean)
    .join(' ');
  return <section {...props} className={classes} />;
}
