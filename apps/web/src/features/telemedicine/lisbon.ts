// Consultations are at Portuguese hours, wherever the browser is. A day is
// 'YYYY-MM-DD', as in <input type="date"> and in the API.
import type { Locale } from '../i18n/locale';

const ZONE = 'Europe/Lisbon';
const HOUR = 3_600_000;

const formatter = (locale: Locale, options: Intl.DateTimeFormatOptions) => new Intl.DateTimeFormat(locale === 'en' ? 'en-GB' : 'pt-PT', { timeZone: ZONE, ...options });
const format = (at: string | Date, locale: Locale, options: Intl.DateTimeFormatOptions) => formatter(locale, options).format(new Date(at));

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
export const dateTimeText = (at: string, locale: Locale) => format(at, locale, { weekday: 'long', day: 'numeric', month: 'long', hour: '2-digit', minute: '2-digit' });
export const periodText = (r: { start_date: string; end_date: string }, locale: Locale) => rangeText(r.start_date, r.end_date, locale, { year: 'numeric' });

/** '21–27 de dezembro', as each language writes it. From one year to the next, the years only show when asked for. */
export function rangeText(from: string, to: string, locale: Locale, more: Intl.DateTimeFormatOptions = {}): string {
  const days = formatter(locale, { day: 'numeric', month: 'long', ...more });
  const [start, end] = [new Date(`${from}T12:00:00Z`), new Date(`${to}T12:00:00Z`)];
  return !more.year && from.slice(0, 4) !== to.slice(0, 4) ? `${days.format(start)} – ${days.format(end)}` : days.formatRange(start, end);
}

/** '28/12'. */
export const shortDayText = (day: string, locale: Locale) => format(`${day}T12:00:00Z`, locale, { day: 'numeric', month: 'short' });

/** The pieces of a calendar tile: 'seg', '28', 'dez'. */
export const tileText = (day: string, locale: Locale) => ({
  // Portuguese has no shorter form in Intl than 'segunda'.
  weekday: format(`${day}T12:00:00Z`, locale, { weekday: 'short' }).slice(0, 3),
  number: String(Number(day.slice(8))),
  month: format(`${day}T12:00:00Z`, locale, { month: 'short' }).replace('.', ''),
});

/** '28 dez – 1 jan', for where rangeText does not fit. */
export const shortRangeText = (from: string, to: string, locale: Locale) =>
  [from, to].map((d) => tileText(d, locale)).map((t) => `${t.number} ${t.month}`).join(' – ');

/** '10:30 – 11:00'. */
export const hoursText = (at: string, minutes: number, locale: Locale) =>
  `${timeText(at, locale)} – ${timeText(new Date(Date.parse(at) + minutes * 60_000).toISOString(), locale)}`;

/** Minutes since midnight in Portugal. */
export function minuteOf(at: string | Date): number {
  const [h, m] = format(at, 'en', { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).split(':').map(Number);
  return h! * 60 + m!;
}

/** 'hoje', 'amanhã', 'ontem', 'dentro de 3 dias'. */
export const fromNowText = (day: string, today: string, locale: Locale) =>
  new Intl.RelativeTimeFormat(locale === 'en' ? 'en-GB' : 'pt-PT', { numeric: 'auto' }).format((Date.parse(day) - Date.parse(today)) / (24 * HOUR), 'day');

/** What is left, in its largest unit: { number: '3', unit: 'dias' }. Days are those of the calendar, as in fromNowText. */
export function leftText(at: string, now: number, locale: Locale): { number: string; unit: string } {
  const left = Math.max(0, Date.parse(at) - now);
  const days = Math.round((Date.parse(dayOf(at)) - Date.parse(dayOf(new Date(now)))) / (24 * HOUR));
  const [n, unit] = left >= 24 * HOUR ? [days, 'day'] : left >= HOUR ? [Math.floor(left / HOUR), 'hour'] : [Math.ceil(left / 60_000), 'minute'];
  const parts = new Intl.NumberFormat(locale === 'en' ? 'en-GB' : 'pt-PT', { style: 'unit', unit, unitDisplay: 'long' }).formatToParts(n);
  return { number: String(n), unit: parts.find((p) => p.type === 'unit')?.value.trim() ?? '' };
}

/** '08:41', minutes and seconds. */
export const clockText = (ms: number) => [ms / 60_000, (ms / 1000) % 60].map((n) => String(Math.floor(n)).padStart(2, '0')).join(':');
