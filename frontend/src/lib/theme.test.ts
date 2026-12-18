import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  THEME_STORAGE_KEY,
  getThemePreference,
  initTheme,
  resolveTheme,
  setThemePreference,
  subscribeTheme,
} from './theme';

function mockMatchMedia(initialMatches: boolean) {
  let matches = initialMatches;
  const listeners = new Set<(event: MediaQueryListEvent) => void>();

  const mql = {
    get matches() {
      return matches;
    },
    media: '(prefers-color-scheme: dark)',
    onchange: null,
    addEventListener: vi.fn((type: string, cb: (event: MediaQueryListEvent) => void) => {
      if (type === 'change') listeners.add(cb);
    }),
    removeEventListener: vi.fn((type: string, cb: (event: MediaQueryListEvent) => void) => {
      if (type === 'change') listeners.delete(cb);
    }),
    addListener: vi.fn(),
    removeListener: vi.fn(),
    dispatchEvent: vi.fn(),
  } as unknown as MediaQueryList;

  vi.stubGlobal(
    'matchMedia',
    vi.fn(() => mql),
  );

  return {
    setMatches(next: boolean) {
      matches = next;
      const event = { matches: next, media: '(prefers-color-scheme: dark)' } as MediaQueryListEvent;
      for (const cb of listeners) {
        cb(event);
      }
    },
    mql,
  };
}

describe('theme manager', () => {
  beforeEach(() => {
    window.localStorage.clear();
    document.documentElement.removeAttribute('data-theme');
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('defaults to system preference and resolves via matchMedia', () => {
    mockMatchMedia(false);
    expect(getThemePreference()).toBe('system');
    expect(resolveTheme()).toBe('light');

    mockMatchMedia(true);
    expect(resolveTheme()).toBe('dark');
  });

  it('ignores invalid stored values and safely handles localStorage errors', () => {
    mockMatchMedia(false);
    window.localStorage.setItem(THEME_STORAGE_KEY, 'violet-custom');
    expect(getThemePreference()).toBe('system');

    const getSpy = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new DOMException('Blocked', 'SecurityError');
    });
    expect(getThemePreference()).toBe('system');
    getSpy.mockRestore();

    const setSpy = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('Quota exceeded', 'QuotaExceededError');
    });
    expect(() => setThemePreference('dark')).not.toThrow();
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(getThemePreference()).toBe('dark');
    setSpy.mockRestore();
    setThemePreference('light');
    expect(getThemePreference()).toBe('light');
  });

  it('persists explicit light/dark preferences and removes data-theme for system', () => {
    mockMatchMedia(true);

    setThemePreference('light');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('light');
    expect(document.documentElement.getAttribute('data-theme')).toBe('light');
    expect(resolveTheme()).toBe('light');

    setThemePreference('dark');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(resolveTheme()).toBe('dark');

    setThemePreference('system');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('system');
    expect(document.documentElement.hasAttribute('data-theme')).toBe(false);
    expect(resolveTheme()).toBe('dark');
  });

  it('notifies subscribers on preference, system media, and storage changes', () => {
    const media = mockMatchMedia(false);
    const cleanup = initTheme();
    const events: Array<{ preference: string; resolved: string }> = [];
    const unsubscribe = subscribeTheme((state) => {
      events.push(state);
    });

    setThemePreference('dark');
    expect(events).toEqual([{ preference: 'dark', resolved: 'dark' }]);

    // System change does not override explicit preference.
    media.setMatches(true);
    expect(events).toHaveLength(1);

    // Switching back to system notifies and tracks OS theme changes.
    setThemePreference('system');
    media.setMatches(false);
    media.setMatches(true);
    expect(events).toEqual([
      { preference: 'dark', resolved: 'dark' },
      { preference: 'system', resolved: 'dark' },
      { preference: 'system', resolved: 'light' },
      { preference: 'system', resolved: 'dark' },
    ]);

    // Cross-tab storage event updates DOM and notifies.
    window.localStorage.setItem(THEME_STORAGE_KEY, 'light');
    window.dispatchEvent(
      new StorageEvent('storage', { key: THEME_STORAGE_KEY, newValue: 'light' }),
    );
    expect(document.documentElement.getAttribute('data-theme')).toBe('light');
    expect(events.at(-1)).toEqual({ preference: 'light', resolved: 'light' });

    unsubscribe();
    cleanup();
  });
});
