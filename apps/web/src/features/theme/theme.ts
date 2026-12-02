// Theme preference. With no saved choice the site follows the system
// (prefers-color-scheme, handled in tokens.css). A saved choice is applied
// as <html data-theme="..."> before the first paint by the script in index.html.
export type Theme = 'light' | 'dark';

export const THEME_STORAGE_KEY = 'voltik-theme';
const CHANGE_EVENT = 'voltik-theme-change';

export function systemTheme(): Theme {
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
}

export function currentTheme(): Theme {
  const forced = document.documentElement.dataset.theme;
  return forced === 'light' || forced === 'dark' ? forced : systemTheme();
}

export function applyTheme(theme: Theme): void {
  document.documentElement.dataset.theme = theme;
  try {
    window.localStorage.setItem(THEME_STORAGE_KEY, theme);
  } catch {
    // Storage can be blocked (private mode, strict settings). The theme
    // still applies for this visit; it just isn't remembered.
  }
  window.dispatchEvent(new Event(CHANGE_EVENT));
}

/** For useSyncExternalStore: every toggle on the page re-renders together. */
export function subscribeTheme(onChange: () => void): () => void {
  const media = window.matchMedia('(prefers-color-scheme: dark)');
  window.addEventListener(CHANGE_EVENT, onChange);
  media.addEventListener?.('change', onChange);
  return () => {
    window.removeEventListener(CHANGE_EVENT, onChange);
    media.removeEventListener?.('change', onChange);
  };
}
