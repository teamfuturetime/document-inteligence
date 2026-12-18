import { useSyncExternalStore } from 'react';
import {
  getThemePreference,
  setThemePreference,
  subscribeTheme,
  type ThemePreference,
} from '../lib/theme';
import { Icon } from './Icon';

const OPTIONS = [
  { value: 'light', label: 'Sáng', icon: 'sun' },
  { value: 'dark', label: 'Tối', icon: 'moon' },
  { value: 'system', label: 'Hệ thống', icon: 'monitor' },
] as const;

export function ThemeToggle({ className = '' }: { className?: string }) {
  const preference = useSyncExternalStore(subscribeTheme, getThemePreference, () => 'system');
  const current = OPTIONS.find((option) => option.value === preference)!;

  return (
    <label className={`theme-toggle ${className}`} title={`Giao diện: ${current.label}`}>
      <Icon name={current.icon} size={17} />
      <select
        aria-label="Chế độ giao diện"
        value={preference}
        onChange={(event) => setThemePreference(event.target.value as ThemePreference)}
      >
        {OPTIONS.map(({ value, label }) => (
          <option key={value} value={value}>
            {label}
          </option>
        ))}
      </select>
      <Icon name="chevronDown" size={14} />
    </label>
  );
}
