import { useSyncExternalStore } from 'react';

import { currentLocale, DEFAULT_LOCALE, subscribeLocale, type Locale } from './locale';

/** The same text in every language. The type makes a missing translation a compile error. */
export type Localized<T> = Record<Locale, T>;

export function useLocale(): Locale {
  return useSyncExternalStore(subscribeLocale, currentLocale, () => DEFAULT_LOCALE);
}

/**
 * Picks the copy for the current language. Each page keeps its texts next to
 * it, as `{ pt: {...}, en: {...} }`, so a change to one language sits beside
 * the other and the compiler checks that both have the same shape.
 */
export function useCopy<T>(copy: Localized<T>): T {
  return copy[useLocale()];
}
