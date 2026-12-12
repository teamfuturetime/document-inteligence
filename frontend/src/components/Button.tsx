import type { ButtonHTMLAttributes } from 'react';
export function Button({
  className = '',
  variant = 'secondary',
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: 'primary' | 'secondary' | 'quiet' }) {
  return (
    <button
      type="button"
      {...props}
      className={`ui-button ${variant === 'primary' ? 'primary' : variant === 'quiet' ? 'text-button' : ''} ${className}`}
    />
  );
}
