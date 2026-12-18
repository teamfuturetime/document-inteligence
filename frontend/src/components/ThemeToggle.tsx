import { useSyncExternalStore } from 'react';
import {
  getThemePreference,
  setThemePreference,
  subscribeTheme,
  type ThemePreference,
} from '../lib/theme';
import { Icon, type IconName } from './Icon';

const OPTIONS: ReadonlyArray<{
  value: ThemePreference;
  label: string;
  ariaLabel: string;
  icon: IconName;
}> = [
  { value: 'light', label: 'Sáng', ariaLabel: 'Giao diện sáng', icon: 'sun' },
  { value: 'dark', label: 'Tối', ariaLabel: 'Giao diện tối', icon: 'moon' },
  {
    value: 'system',
    label: 'Hệ thống',
    ariaLabel: 'Giao diện theo hệ thống',
    icon: 'monitor',
  },
];

export function ThemeToggle({
  compact = false,
  className = '',
}: {
  compact?: boolean;
  className?: string;
}) {
  const preference = useSyncExternalStore(subscribeTheme, getThemePreference, () => 'system');
  const classes = ['theme-toggle', compact ? 'theme-toggle-compact' : '', className]
    .filter(Boolean)
    .join(' ');

  return (
    <div className={classes} role="group" aria-label="Chế độ giao diện">
      {OPTIONS.map((option) => {
        const active = preference === option.value;
        return (
          <button
            key={option.value}
            type="button"
            className={active ? 'theme-toggle-btn is-active' : 'theme-toggle-btn'}
            aria-pressed={active}
            aria-label={option.ariaLabel}
            title={option.ariaLabel}
            onClick={() => setThemePreference(option.value)}
          >
            <Icon name={option.icon} size={16} />
            <span className="theme-toggle-label">{option.label}</span>
          </button>
        );
      })}
    </div>
  );
}
