import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import { THEME_STORAGE_KEY } from '../lib/theme';
import { ThemeToggle } from './ThemeToggle';

describe('ThemeToggle', () => {
  beforeEach(() => {
    window.localStorage.clear();
    document.documentElement.removeAttribute('data-theme');
  });

  it('renders Sáng, Tối, and Hệ thống controls with system active by default', () => {
    render(<ThemeToggle />);

    const group = screen.getByRole('group', { name: 'Chế độ giao diện' });
    expect(group).toBeVisible();

    const lightBtn = screen.getByRole('button', { name: 'Giao diện sáng' });
    const darkBtn = screen.getByRole('button', { name: 'Giao diện tối' });
    const systemBtn = screen.getByRole('button', { name: 'Giao diện theo hệ thống' });

    expect(lightBtn).toHaveAttribute('aria-pressed', 'false');
    expect(darkBtn).toHaveAttribute('aria-pressed', 'false');
    expect(systemBtn).toHaveAttribute('aria-pressed', 'true');
  });

  it('switches themes, updates aria-pressed, and persists to localStorage', () => {
    render(<ThemeToggle />);

    const lightBtn = screen.getByRole('button', { name: 'Giao diện sáng' });
    const darkBtn = screen.getByRole('button', { name: 'Giao diện tối' });
    const systemBtn = screen.getByRole('button', { name: 'Giao diện theo hệ thống' });

    fireEvent.click(darkBtn);
    expect(darkBtn).toHaveAttribute('aria-pressed', 'true');
    expect(systemBtn).toHaveAttribute('aria-pressed', 'false');
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');

    fireEvent.click(lightBtn);
    expect(lightBtn).toHaveAttribute('aria-pressed', 'true');
    expect(darkBtn).toHaveAttribute('aria-pressed', 'false');
    expect(document.documentElement.getAttribute('data-theme')).toBe('light');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('light');

    fireEvent.click(systemBtn);
    expect(systemBtn).toHaveAttribute('aria-pressed', 'true');
    expect(document.documentElement.hasAttribute('data-theme')).toBe(false);
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('system');
  });

  it('synchronizes multiple ThemeToggle instances', () => {
    render(
      <>
        <ThemeToggle />
        <ThemeToggle compact />
      </>,
    );

    const darkButtons = screen.getAllByRole('button', { name: 'Giao diện tối' });
    expect(darkButtons).toHaveLength(2);

    fireEvent.click(darkButtons[0]);
    expect(darkButtons[0]).toHaveAttribute('aria-pressed', 'true');
    expect(darkButtons[1]).toHaveAttribute('aria-pressed', 'true');
  });
});
