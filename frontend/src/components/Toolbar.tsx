import type { HTMLAttributes } from 'react';

export function Toolbar({
  className = '',
  align = 'start',
  ...props
}: HTMLAttributes<HTMLDivElement> & { align?: 'start' | 'end' | 'between' }) {
  const alignClass =
    align === 'end' ? 'ui-toolbar-end' : align === 'between' ? 'ui-toolbar-between' : '';
  const classes = ['ui-toolbar', alignClass, className].filter(Boolean).join(' ');
  return <div {...props} className={classes} />;
}
