// Site language. Portuguese (Portugal) is the default and the source of every
// text; English mirrors it. A saved choice is applied as <html lang="..."> before
// the first paint by the script in index.html, so <html lang> is the single
// source of truth: screen readers, hyphenation and this module all read it.
export type Locale = 'pt' | 'en';

export const DEFAULT_LOCALE: Locale = 'pt';
export const LOCALE_STORAGE_KEY = 'voltik-locale';
const CHANGE_EVENT = 'voltik-locale-change';

/** Each language is named in itself, so people find their own. */
export const LOCALES: { id: Locale; name: string; short: string; htmlLang: string }[] = [
  { id: 'pt', name: 'Português', short: 'PT', htmlLang: 'pt-PT' },
  { id: 'en', name: 'English', short: 'EN', htmlLang: 'en' },
];

export function currentLocale(): Locale {
  return document.documentElement.lang.toLowerCase().startsWith('en') ? 'en' : DEFAULT_LOCALE;
}

export function applyLocale(locale: Locale): void {
  const meta = LOCALES.find((l) => l.id === locale)!;
  document.documentElement.lang = meta.htmlLang;
  try {
    window.localStorage.setItem(LOCALE_STORAGE_KEY, locale);
  } catch {
    // Storage can be blocked (private mode, strict settings). The language
    // still applies for this visit; it just isn't remembered.
  }
  window.dispatchEvent(new Event(CHANGE_EVENT));
}

/** For useSyncExternalStore: every switcher and every text on the page update together. */
export function subscribeLocale(onChange: () => void): () => void {
  window.addEventListener(CHANGE_EVENT, onChange);
  return () => window.removeEventListener(CHANGE_EVENT, onChange);
}
