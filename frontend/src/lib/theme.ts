export type ThemePreference = 'light' | 'dark' | 'system';
export type ResolvedTheme = 'light' | 'dark';

export interface ThemeState {
  preference: ThemePreference;
  resolved: ResolvedTheme;
}

export type ThemeListener = (state: ThemeState) => void;

export const THEME_STORAGE_KEY = 'docintel.theme';

const DARK_MEDIA_QUERY = '(prefers-color-scheme: dark)';
const listeners = new Set<ThemeListener>();
let unsavedPreference: ThemePreference | undefined;

function isThemePreference(value: unknown): value is ThemePreference {
  return value === 'light' || value === 'dark' || value === 'system';
}

function getSystemTheme(): ResolvedTheme {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
    return 'light';
  }
  try {
    return window.matchMedia(DARK_MEDIA_QUERY).matches ? 'dark' : 'light';
  } catch {
    return 'light';
  }
}

function applyDocumentTheme(preference: ThemePreference): void {
  if (typeof document === 'undefined') {
    return;
  }
  const root = document.documentElement;
  if (preference === 'light' || preference === 'dark') {
    root.setAttribute('data-theme', preference);
  } else {
    root.removeAttribute('data-theme');
  }
}

function notifyListeners(preference: ThemePreference): void {
  const state: ThemeState = {
    preference,
    resolved: resolveTheme(preference),
  };
  for (const listener of listeners) {
    listener(state);
  }
}

export function getThemePreference(): ThemePreference {
  if (typeof window === 'undefined') {
    return 'system';
  }
  if (unsavedPreference) return unsavedPreference;
  try {
    const stored = window.localStorage.getItem(THEME_STORAGE_KEY);
    return isThemePreference(stored) ? stored : 'system';
  } catch {
    return 'system';
  }
}

export function resolveTheme(preference: ThemePreference = getThemePreference()): ResolvedTheme {
  return preference === 'system' ? getSystemTheme() : preference;
}

export function setThemePreference(preference: ThemePreference): void {
  const next: ThemePreference = isThemePreference(preference) ? preference : 'system';
  if (typeof window !== 'undefined') {
    try {
      window.localStorage.setItem(THEME_STORAGE_KEY, next);
      unsavedPreference = undefined;
    } catch {
      unsavedPreference = next;
    }
  }
  applyDocumentTheme(next);
  notifyListeners(next);
}

export function subscribeTheme(listener: ThemeListener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

export function initTheme(): () => void {
  const initial = getThemePreference();
  applyDocumentTheme(initial);

  if (typeof window === 'undefined') {
    return () => {};
  }

  const handleStorage = (event: StorageEvent) => {
    if (event.key !== null && event.key !== THEME_STORAGE_KEY) {
      return;
    }
    unsavedPreference = undefined;
    const updated = getThemePreference();
    applyDocumentTheme(updated);
    notifyListeners(updated);
  };

  window.addEventListener('storage', handleStorage);

  let mediaQuery: MediaQueryList | null = null;
  const handleMediaChange = () => {
    const current = getThemePreference();
    if (current === 'system') {
      applyDocumentTheme('system');
      notifyListeners('system');
    }
  };

  if (typeof window.matchMedia === 'function') {
    try {
      mediaQuery = window.matchMedia(DARK_MEDIA_QUERY);
      if (typeof mediaQuery.addEventListener === 'function') {
        mediaQuery.addEventListener('change', handleMediaChange);
      } else if (typeof mediaQuery.addListener === 'function') {
        mediaQuery.addListener(handleMediaChange);
      }
    } catch {
      mediaQuery = null;
    }
  }

  return () => {
    window.removeEventListener('storage', handleStorage);
    if (mediaQuery) {
      if (typeof mediaQuery.removeEventListener === 'function') {
        mediaQuery.removeEventListener('change', handleMediaChange);
      } else if (typeof mediaQuery.removeListener === 'function') {
        mediaQuery.removeListener(handleMediaChange);
      }
    }
  };
}
