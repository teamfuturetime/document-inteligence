import { fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { THEME_STORAGE_KEY } from '../lib/theme';
import { AppNavigation } from './AppNavigation';

const originalShow = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'showModal');
const originalClose = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'close');

beforeEach(() => {
  window.localStorage.clear();
  document.documentElement.removeAttribute('data-theme');
  Object.defineProperty(HTMLDialogElement.prototype, 'showModal', {
    configurable: true,
    value: function (this: HTMLDialogElement) {
      this.setAttribute('open', '');
    },
  });
  Object.defineProperty(HTMLDialogElement.prototype, 'close', {
    configurable: true,
    value: function (this: HTMLDialogElement) {
      this.removeAttribute('open');
      this.dispatchEvent(new Event('close'));
    },
  });
});

afterEach(() => {
  for (const [name, original] of [
    ['showModal', originalShow],
    ['close', originalClose],
  ] as const) {
    if (original) Object.defineProperty(HTMLDialogElement.prototype, name, original);
    else Reflect.deleteProperty(HTMLDialogElement.prototype, name);
  }
});

describe('navigation drawer contract', () => {
  it('closes only after the parent accepts navigation', () => {
    const navigate = vi.fn(() => true);
    render(<AppNavigation active="intro" onNavigate={navigate} />);
    fireEvent.click(screen.getByRole('button', { name: 'Mở điều hướng' }));
    const drawer = screen.getByRole('dialog', { name: 'Điều hướng di động' });
    fireEvent.click(within(drawer).getByRole('button', { name: 'Xử lý tài liệu' }));
    expect(navigate).toHaveBeenCalledWith('workspace');
    expect(drawer).not.toHaveAttribute('open');
    expect(screen.getByRole('button', { name: 'Mở điều hướng' })).toHaveAttribute(
      'aria-expanded',
      'false',
    );
  });

  it('keeps the drawer and unsaved explanation when navigation is rejected', () => {
    const navigate = vi.fn(() => false);
    render(
      <AppNavigation
        active="workspace"
        showDemo
        onNavigate={navigate}
        blockedMessage="Hãy lưu bản nháp trước."
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Mở điều hướng' }));
    const drawer = screen.getByRole('dialog', { name: 'Điều hướng di động' });
    fireEvent.click(within(drawer).getByRole('button', { name: 'Mẫu minh họa' }));
    expect(navigate).toHaveBeenCalledWith('demo');
    expect(drawer).toHaveAttribute('open');
    expect(within(drawer).getByRole('alert')).toHaveTextContent('Hãy lưu bản nháp trước.');
  });

  it('dismisses without invoking navigation', () => {
    const navigate = vi.fn(() => true);
    render(<AppNavigation active="intro" onNavigate={navigate} />);
    fireEvent.click(screen.getByRole('button', { name: 'Mở điều hướng' }));
    fireEvent.click(screen.getByRole('button', { name: 'Đóng điều hướng' }));
    expect(navigate).not.toHaveBeenCalled();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('preserves required shell selectors and synchronizes theme controls across header and drawer', () => {
    const navigate = vi.fn(() => true);
    const { container } = render(<AppNavigation active="intro" onNavigate={navigate} />);

    expect(container.querySelector('.top-navigation .brand .brand-mark')).not.toBeNull();
    expect(screen.getByText('Local · 0.6.0')).toBeVisible();

    const headerBanner = screen.getByRole('banner');
    const headerTheme = within(headerBanner).getByRole('button', { name: 'Chế độ tối' });

    fireEvent.click(screen.getByRole('button', { name: 'Mở điều hướng' }));
    const drawer = screen.getByRole('dialog', { name: 'Điều hướng di động' });
    const drawerTheme = within(drawer).getByRole('button', { name: 'Chế độ tối' });

    fireEvent.click(drawerTheme);
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');
    expect(drawerTheme).toHaveAttribute('aria-pressed', 'true');
    expect(headerTheme).toHaveAttribute('aria-pressed', 'true');
  });

  it('closes on backdrop click outside dialog bounds and ignores clicks inside', () => {
    const navigate = vi.fn(() => true);
    render(<AppNavigation active="intro" onNavigate={navigate} />);

    fireEvent.click(screen.getByRole('button', { name: 'Mở điều hướng' }));
    const drawer = screen.getByRole('dialog', { name: 'Điều hướng di động' });
    vi.spyOn(drawer, 'getBoundingClientRect').mockReturnValue({
      left: 0,
      top: 0,
      right: 320,
      bottom: 800,
      width: 320,
      height: 800,
      x: 0,
      y: 0,
      toJSON: () => ({}),
    });

    // Click inside dialog bounds stays open
    fireEvent.pointerDown(drawer, { clientX: 120, clientY: 120 });
    fireEvent.click(drawer, { clientX: 120, clientY: 120 });
    expect(drawer).toHaveAttribute('open');

    // PointerDown + click outside dialog rect dismisses drawer
    fireEvent.pointerDown(drawer, { clientX: 350, clientY: 120 });
    fireEvent.click(drawer, { clientX: 350, clientY: 120 });
    expect(drawer).not.toHaveAttribute('open');
  });
});
