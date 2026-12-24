// Consultations are at Portuguese hours, wherever the browser is. A day is
// 'YYYY-MM-DD', as in <input type="date"> and in the API.
import type { Locale } from '../i18n/locale';

const ZONE = 'Europe/Lisbon';
const HOUR = 3_600_000;

function format(at: string | Date, locale: Locale, options: Intl.DateTimeFormatOptions): string {
  return new Intl.DateTimeFormat(locale === 'en' ? 'en-GB' : 'pt-PT', { timeZone: ZONE, ...options }).format(new Date(at));
}

/** '2026-10-19', the day in Portugal. */
export function dayOf(at: string | Date): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: ZONE, year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date(at));
}

export function addDays(day: string, n: number): string {
  return new Date(Date.parse(`${day}T00:00:00Z`) + n * 24 * HOUR).toISOString().slice(0, 10);
}

/** The Monday of the week of that day. */
export function mondayOf(day: string): string {
  return addDays(day, -((new Date(`${day}T00:00:00Z`).getUTCDay() + 6) % 7));
}

/** The instant the day starts in Portugal: midnight UTC, or an hour before in summer time. */
export function startOf(day: string): Date {
  const utc = Date.parse(`${day}T00:00:00Z`);
  const summer = new Date(utc - HOUR);
  return dayOf(summer) === day ? summer : new Date(utc);
}

export const timeText = (at: string, locale: Locale) => format(at, locale, { hour: '2-digit', minute: '2-digit' });
export const dayText = (day: string, locale: Locale) => format(`${day}T12:00:00Z`, locale, { weekday: 'long', day: 'numeric', month: 'long' });
export const dateTimeText = (at: string, locale: Locale) => format(at, locale, { weekday: 'short', day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });
export const periodText = (r: { start_date: string; end_date: string }, locale: Locale) =>
  [r.start_date, r.end_date].map((d) => format(`${d}T12:00:00Z`, locale, { day: 'numeric', month: 'short', year: 'numeric' })).join(' – ');
