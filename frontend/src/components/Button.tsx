import type { ButtonHTMLAttributes } from 'react';

export function Button({
  className = '',
  variant = 'secondary',
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: 'primary' | 'secondary' | 'quiet' | 'danger';
}) {
  const variantClass =
    variant === 'primary'
      ? 'primary'
      : variant === 'quiet'
        ? 'text-button'
        : variant === 'danger'
          ? 'danger'
          : '';
  const classes = ['ui-button', variantClass, className].filter(Boolean).join(' ');
  return <button type="button" {...props} className={classes} />;
}
