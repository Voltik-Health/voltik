// Days are those of the calendar in Portugal and instants are UTC, as in the
// API (docs/adr/0003). A day is 'YYYY-MM-DD', as in <input type="date">.
import type { Locale } from '../features/i18n/locale';

const ZONE = 'Europe/Lisbon';
export const MINUTE = 60_000;
export const HOUR = 60 * MINUTE;
export const DAY = 24 * HOUR;

type At = string | number | Date;

const format = (at: At, locale: Locale, options: Intl.DateTimeFormatOptions) =>
  new Intl.DateTimeFormat(locale === 'en' ? 'en-GB' : 'pt-PT', { timeZone: ZONE, ...options }).format(new Date(at));

const dayParts = new Intl.DateTimeFormat('en-CA', { timeZone: ZONE, year: 'numeric', month: '2-digit', day: '2-digit' });
const clockParts = new Intl.DateTimeFormat('en-GB', { timeZone: ZONE, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });

/** '2026-12-29', the day in Portugal at that instant. */
export const dayOf = (at: At): string => dayParts.format(new Date(at));

/** '08:05', the hour in Portugal, as in <input type="time">. */
export const clockOf = (at: At): string => clockParts.format(new Date(at));

export function addDays(day: string, n: number): string {
  return new Date(Date.parse(`${day}T00:00:00Z`) + n * DAY).toISOString().slice(0, 10);
}

/** The Monday of the week of that day. */
export const mondayOf = (day: string): string => addDays(day, -((new Date(`${day}T00:00:00Z`).getUTCDay() + 6) % 7));

/** How many days there are from one day to another. */
export const daysBetween = (from: string, to: string): number => Math.round((Date.parse(to) - Date.parse(from)) / DAY);

/** The instant the day starts in Portugal: midnight UTC, or an hour before in summer time. */
export function startOf(day: string): Date {
  const utc = Date.parse(`${day}T00:00:00Z`);
  return dayOf(utc - HOUR) === day ? new Date(utc - HOUR) : new Date(utc);
}

/** The instant of an hour ('08:05') of a day in Portugal. */
export function instantOf(day: string, clock: string): Date {
  const guess = new Date(Date.parse(`${day}T${clock}:00Z`));
  const summer = new Date(guess.getTime() - HOUR);
  return clockOf(summer) === clock ? summer : guess;
}

/** The instants that whole days go from and to, for the API: `to` is not included. */
export const daysToInstants = (from: string, to: string) => ({
  from: startOf(from).toISOString(),
  to: startOf(addDays(to, 1)).toISOString(),
});

/** The other way around: the whole days that an answer of the API is about. */
export const instantsToDays = (from: string, to: string) => ({ from: dayOf(from), to: dayOf(Date.parse(to) - 1) });

/** '10:12'. */
export const timeText = (at: At): string => clockOf(at);

/** 'terça-feira, 29 de dezembro'. */
export const longDayText = (day: string, locale: Locale): string =>
  format(`${day}T12:00:00Z`, locale, { weekday: 'long', day: 'numeric', month: 'long' });

/** '29 dez'. Intl writes '29/12' in Portuguese, so the pieces are put together here. */
export function shortDayText(day: string, locale: Locale): string {
  const month = format(`${day}T12:00:00Z`, locale, { month: 'short' }).replace('.', '');
  return `${Number(day.slice(8))} ${month}`;
}

/** 'seg'. */
export const weekdayText = (day: string, locale: Locale): string =>
  format(`${day}T12:00:00Z`, locale, { weekday: 'short' }).slice(0, 3);

/** '2 de março de 1968'. */
export const dateText = (day: string, locale: Locale): string =>
  format(`${day}T12:00:00Z`, locale, { day: 'numeric', month: 'long', year: 'numeric' });

/** '15–28 de dezembro de 2026'. */
export function periodText(from: string, to: string, locale: Locale): string {
  if (from === to) return dateText(from, locale);
  return new Intl.DateTimeFormat(locale === 'en' ? 'en-GB' : 'pt-PT', {
    timeZone: ZONE, day: 'numeric', month: 'long', year: 'numeric',
  }).formatRange(new Date(`${from}T12:00:00Z`), new Date(`${to}T12:00:00Z`));
}

const words = {
  pt: { today: 'Hoje', yesterday: 'Ontem', tomorrow: 'Amanhã', now: 'agora', minutes: (n: number) => `há ${n} min`, hours: (n: number) => `há ${n} h`, days: (n: number) => (n === 1 ? 'há 1 dia' : `há ${n} dias`) },
  en: { today: 'Today', yesterday: 'Yesterday', tomorrow: 'Tomorrow', now: 'just now', minutes: (n: number) => `${n} min ago`, hours: (n: number) => `${n} h ago`, days: (n: number) => (n === 1 ? '1 day ago' : `${n} days ago`) },
} satisfies Record<Locale, unknown>;

/** 'Hoje', 'Ontem', 'Amanhã' or '26 nov'. */
export function dayName(day: string, locale: Locale, today = dayOf(Date.now())): string {
  const t = words[locale];
  const names: Record<number, string> = { [-1]: t.yesterday, 0: t.today, 1: t.tomorrow };
  return names[daysBetween(today, day)] ?? shortDayText(day, locale);
}

/** 'Hoje, 10:12' or '26 nov, 22:05'. */
export const whenText = (at: At, locale: Locale): string => `${dayName(dayOf(at), locale)}, ${timeText(at)}`;

/** 'agora', 'há 4 min', 'há 2 h', 'há 3 dias'. */
export function agoText(at: At, now: number, locale: Locale): string {
  const t = words[locale];
  const gone = Math.max(0, now - new Date(at).getTime());
  if (gone < MINUTE) return t.now;
  if (gone < HOUR) return t.minutes(Math.floor(gone / MINUTE));
  if (gone < DAY) return t.hours(Math.floor(gone / HOUR));
  return t.days(Math.floor(gone / DAY));
}

/** '2 h 30 min', '45 min'. */
export function durationText(minutes: number): string {
  const hours = Math.floor(minutes / 60);
  const rest = Math.round(minutes % 60);
  if (!hours) return `${rest} min`;
  return rest ? `${hours} h ${rest} min` : `${hours} h`;
}
