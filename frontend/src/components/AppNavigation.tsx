import { Icon } from './Icon';
import { StatusPill } from './StatusPill';
export type AppPage = 'intro' | 'workspace' | 'demo';
const items = [
  { page: 'intro', label: 'Giới thiệu', icon: 'grid' },
  { page: 'workspace', label: 'Xử lý tài liệu', icon: 'document' },
  { page: 'demo', label: 'Mẫu minh họa', icon: 'sample' },
] as const;
type Props = { active: AppPage; onNavigate: (page: AppPage) => void };
function MenuContent({ active, onNavigate }: Props) {
  return (
    <>
      <a
        className="brand"
        href="#"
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
  return (
    <>
      <aside className="app-sidebar">
        <MenuContent {...props} />
      </aside>
      <header className="app-header">
        <span className="header-location">
          Workspace <span aria-hidden="true">/</span>{' '}
          <strong>{items.find((item) => item.page === props.active)?.label}</strong>
        </span>
        <StatusPill tone="info">Local · 0.6.0</StatusPill>
      </header>
    </>
  );
}
