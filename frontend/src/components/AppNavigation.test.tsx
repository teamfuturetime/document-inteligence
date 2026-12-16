import { fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppNavigation } from './AppNavigation';
const originalShow = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'showModal');
const originalClose = Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, 'close');
beforeEach(() => {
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
});
