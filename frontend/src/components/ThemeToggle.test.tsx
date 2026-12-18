import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import { THEME_STORAGE_KEY } from '../lib/theme';
import { ThemeToggle } from './ThemeToggle';

describe('ThemeToggle', () => {
  beforeEach(() => {
    window.localStorage.clear();
    document.documentElement.removeAttribute('data-theme');
  });

  it('shows a single picker with system selected by default', () => {
    render(<ThemeToggle />);
    const picker = screen.getByRole('combobox', { name: 'Chế độ giao diện' });
    expect(picker).toHaveDisplayValue('Hệ thống');
    expect(screen.getAllByRole('option').map((item) => item.textContent)).toEqual([
      'Sáng',
      'Tối',
      'Hệ thống',
    ]);
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });

  it('persists each choice and applies explicit overrides', () => {
    render(<ThemeToggle />);
    const picker = screen.getByRole('combobox');
    for (const value of ['dark', 'light', 'system']) {
      fireEvent.change(picker, { target: { value } });
      expect(picker).toHaveValue(value);
      expect(document.documentElement.getAttribute('data-theme')).toBe(
        value === 'system' ? null : value,
      );
      expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe(value);
    }
  });

  it('synchronizes the header and drawer', () => {
    render(
      <>
        <ThemeToggle />
        <ThemeToggle />
      </>,
    );
    const [header, drawer] = screen.getAllByRole('combobox');
    fireEvent.change(header, { target: { value: 'dark' } });
    expect(header).toHaveValue('dark');
    expect(drawer).toHaveValue('dark');
  });
});
