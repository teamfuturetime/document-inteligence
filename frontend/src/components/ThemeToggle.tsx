import { useSyncExternalStore } from 'react';
import { resolveTheme, setThemePreference, subscribeTheme } from '../lib/theme';
import { Icon } from './Icon';

export function ThemeToggle() {
  const dark = useSyncExternalStore(subscribeTheme, resolveTheme) === 'dark';

  return (
    <button
      type="button"
      className="theme-toggle"
      aria-label="Chế độ tối"
      aria-pressed={dark}
      title={dark ? 'Chuyển sang giao diện sáng' : 'Chuyển sang giao diện tối'}
      onClick={() => setThemePreference(dark ? 'light' : 'dark')}
    >
      <Icon name={dark ? 'sun' : 'moon'} size={19} />
    </button>
  );
}
