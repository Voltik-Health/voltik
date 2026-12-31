// What people type about themselves, turned into what the API takes. The rules are
// those of the Android app (ui/patient/PersonalEdit.kt). `null` means that it
// cannot be right.
import type { Locale } from '../features/i18n/locale';

export const FIRST_BIRTH_DATE = '1900-01-01';

/** At most two decimals, with a comma or a point. */
const decimal = (text: string): number | null => (/^\d{1,4}([.,]\d{0,2})?$/.test(text.trim()) ? Number(text.trim().replace(',', '.')) : null);

/** '72,5' is 72.5 kg. */
export function parseWeight(text: string): number | null {
  const kg = decimal(text);
  return kg !== null && kg >= 2 && kg <= 500 ? kg : null;
}

/** '172' is 172 cm, and so is '1,72': nobody is 1.72 cm tall. */
export function parseHeight(text: string): number | null {
  const typed = decimal(text);
  if (typed === null) return null;
  const cm = typed < 3 ? Math.round(typed * 100) : typed;
  return Number.isInteger(cm) && cm >= 30 && cm <= 260 ? cm : null;
}

export type Phone = { number: string } | { problem: 'short' | 'long' | 'unknown' };

/**
 * '912 345 678', '00351 912345678' and '+34 612 345 678' become '+351912345678' and
 * '+34612345678', which is how the API keeps them. Without a country code it is a
 * number of Portugal, and those have nine digits that start with 9, 2 or 3.
 */
export function parsePhone(typed: string): Phone {
  const text = typed.trim();
  if (/[^\d\s+().\-/]/.test(text) || text.lastIndexOf('+') > 0) return { problem: 'unknown' };
  let digits = text.replace(/\D/g, '');
  let abroad = text.startsWith('+');
  if (!abroad && (digits.startsWith('00') || (digits.length === 12 && digits.startsWith('351')))) {
    digits = digits.replace(/^00/, '');
    abroad = true;
  }
  if (!abroad || digits.startsWith('351')) {
    const national = abroad ? digits.slice(3) : digits;
    if (national.length !== 9) return { problem: national.length < 9 ? 'short' : 'long' };
    return /^[923]/.test(national) ? { number: `+351${national}` } : { problem: 'unknown' };
  }
  if (/^[1-9]\d{7,14}$/.test(digits)) return { number: `+${digits}` };
  if (digits.length < 8) return { problem: 'short' };
  return { problem: digits.length > 15 ? 'long' : 'unknown' };
}

/** '+351912345678' as people write it in Portugal, '912 345 678'. The others keep their code. */
export function phoneText(number: string): string {
  const national = /^\+351(\d{3})(\d{3})(\d{3})$/.exec(number);
  return national ? national.slice(1).join(' ') : number;
}

/** Every decimal that was saved, so opening the form and saving it changes nothing. */
export const decimalText = (value: number | null, locale: Locale): string =>
  value === null ? '' : locale === 'en' ? String(value) : String(value).replace('.', ',');
