import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import { THEME_STORAGE_KEY } from '../lib/theme';
import { ThemeToggle } from './ThemeToggle';

describe('ThemeToggle', () => {
  beforeEach(() => {
    window.localStorage.clear();
    document.documentElement.removeAttribute('data-theme');
  });

  it('shows one toggle without a menu', () => {
    render(<ThemeToggle />);
    expect(screen.getByRole('button', { name: 'Chế độ tối' })).toHaveAttribute(
      'aria-pressed',
      'false',
    );
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBeNull();
  });

  it('alternates between dark and light on each click', () => {
    render(<ThemeToggle />);
    const toggle = screen.getByRole('button');
    for (const value of ['dark', 'light', 'dark']) {
      fireEvent.click(toggle);
      expect(toggle).toHaveAttribute('aria-pressed', String(value === 'dark'));
      expect(document.documentElement.getAttribute('data-theme')).toBe(value);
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
    const [header, drawer] = screen.getAllByRole('button');
    fireEvent.click(header);
    expect(header).toHaveAttribute('aria-pressed', 'true');
    expect(drawer).toHaveAttribute('aria-pressed', 'true');
  });
});
