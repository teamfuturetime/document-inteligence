import type { ComponentProps } from 'react';
export function TextInput({ className = '', ...props }: ComponentProps<'input'>) {
  return <input {...props} className={`form-control ${className}`} />;
}
export function SelectControl({ className = '', ...props }: ComponentProps<'select'>) {
  return <select {...props} className={`form-control ${className}`} />;
}
