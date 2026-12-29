import type { Locale } from '../features/i18n/locale';

/** '1,5' in Portuguese and '1.5' in English; whole numbers have no decimals. */
export function num(value: number, locale: Locale, digits = 1): string {
  return new Intl.NumberFormat(locale === 'en' ? 'en-GB' : 'pt-PT', { maximumFractionDigits: digits }).format(value);
}

/** Reads what a person typed: '1,5' and '1.5' are the same. Empty or not a number gives null. */
export function parseNumber(text: string): number | null {
  const clean = text.trim().replace(',', '.');
  if (clean === '') return null;
  const value = Number(clean);
  return Number.isFinite(value) ? value : null;
}
