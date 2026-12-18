import { useId, useRef, useState } from 'react';
import { Icon } from './Icon';
import { StatusPill } from './StatusPill';
import { ThemeToggle } from './ThemeToggle';

export type AppPage = 'intro' | 'workspace' | 'demo';

const items = [
  { page: 'intro', label: 'Giới thiệu', icon: 'grid' },
  { page: 'workspace', label: 'Xử lý tài liệu', icon: 'document' },
  { page: 'demo', label: 'Mẫu minh họa', icon: 'sample' },
] as const;

type Props = { active: AppPage; onNavigate: (page: AppPage) => boolean; blockedMessage?: string };

function MenuContent({ active, onNavigate }: Props) {
  return (
    <>
      <a
        className="brand"
        href="#main-content"
        onClick={(event) => {
          event.preventDefault();
          onNavigate('intro');
        }}
      >
        <span className="brand-mark">
          <Icon name="document" size={23} />
        </span>
        <span>
          DocIntel<small>Biểu mẫu tiếng Việt</small>
        </span>
      </a>
      <p className="nav-caption">Không gian tài liệu</p>
      <nav aria-label="Điều hướng chính">
        {items.map((item) => (
          <button
            key={item.page}
            type="button"
            aria-current={active === item.page ? 'page' : undefined}
            onClick={() => onNavigate(item.page)}
          >
            <Icon name={item.icon} />
            <span>{item.label}</span>
          </button>
        ))}
      </nav>
      <div className="sidebar-note">
        <Icon name="lock" />
        <p>
          Dữ liệu lưu trên máy<small>Chỉ dùng synthetic/sample hợp lệ.</small>
        </p>
      </div>
    </>
  );
}

export function AppNavigation(props: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  const pointerDownOutside = useRef(false);
  const dialogId = useId();
  const [open, setOpen] = useState(false);

  const close = () => {
    dialog.current?.close();
    setOpen(false);
  };

  const isOutsideDialog = (clientX: number, clientY: number) => {
    const el = dialog.current;
    if (!el) return false;
    const rect = el.getBoundingClientRect();
    return (
      clientX < rect.left || clientX > rect.right || clientY < rect.top || clientY > rect.bottom
    );
  };

  return (
    <>
      <aside className="app-sidebar">
        <MenuContent {...props} />
      </aside>
      <header className="app-header">
        <button
          type="button"
          className="menu-trigger"
          aria-label="Mở điều hướng"
          aria-expanded={open}
          aria-controls={dialogId}
          onClick={() => {
            dialog.current?.showModal();
            setOpen(true);
          }}
        >
          <Icon name="menu" />
        </button>
        <span className="header-location">
          <span className="header-prefix">
            Workspace <span aria-hidden="true">/</span>
          </span>
          <strong>{items.find((item) => item.page === props.active)?.label}</strong>
        </span>
        <div className="header-actions">
          <ThemeToggle className="header-theme-toggle" />
          <StatusPill tone="info" dot>
            Local · 0.6.0
          </StatusPill>
        </div>
      </header>
      <dialog
        ref={dialog}
        id={dialogId}
        className="navigation-drawer"
        aria-label="Điều hướng di động"
        onClose={() => setOpen(false)}
        onPointerDown={(event) => {
          pointerDownOutside.current =
            event.target === dialog.current && isOutsideDialog(event.clientX, event.clientY);
        }}
        onClick={(event) => {
          if (
            pointerDownOutside.current &&
            event.target === dialog.current &&
            isOutsideDialog(event.clientX, event.clientY)
          ) {
            close();
          }
          pointerDownOutside.current = false;
        }}
      >
        <button
          type="button"
          className="drawer-close"
          autoFocus
          onClick={close}
          aria-label="Đóng điều hướng"
        >
          <Icon name="close" />
        </button>
        <MenuContent
          active={props.active}
          onNavigate={(page) => {
            const accepted = props.onNavigate(page);
            if (accepted) close();
            return accepted;
          }}
        />
        <div className="drawer-theme-section">
          <ThemeToggle className="drawer-theme-toggle" />
        </div>
        {props.blockedMessage && (
          <p role="alert" className="notice">
            {props.blockedMessage}
          </p>
        )}
      </dialog>
    </>
  );
}
