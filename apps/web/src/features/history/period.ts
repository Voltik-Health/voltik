import type { ReportCreate } from '../../api/types';
import { addDays, daysBetween } from '../../lib/dates';

export type PeriodId = 'dia' | 'semana' | 'mes' | 'datas';
/** Whole days, both ends included, as 'YYYY-MM-DD'. */
export type Period = { id: PeriodId; from: string; to: string };

/** The longest period the API takes. */
export const MAX_DAYS = 90;

export const daysOf = ({ from, to }: Pick<Period, 'from' | 'to'>): number => daysBetween(from, to) + 1;

const isDay = (text: string | null): text is string => text !== null && /^\d{4}-\d\d-\d\d$/.test(text) && !Number.isNaN(Date.parse(text));

/** What is wrong with two days that were picked, or nothing. */
export function datesProblem(from: string, to: string, today: string): 'missing' | 'order' | 'future' | 'long' | null {
  if (!isDay(from) || !isDay(to)) return 'missing';
  if (from > to) return 'order';
  if (to > today) return 'future';
  return daysOf({ from, to }) > MAX_DAYS ? 'long' : null;
}

/**
 * The period that the address asks for: `?periodo=dia&dia=…`, `?periodo=mes`,
 * `?periodo=datas&de=…&ate=…`. Whatever is missing or wrong falls back to the last days.
 */
export function periodFrom(params: URLSearchParams, today: string): Period {
  const id = params.get('periodo');
  if (id === 'dia') {
    const day = params.get('dia');
    const on = isDay(day) && day <= today ? day : today;
    return { id, from: on, to: on };
  }
  if (id === 'mes') return { id, from: addDays(today, -29), to: today };
  if (id === 'datas') {
    const from = params.get('de') ?? '';
    const to = params.get('ate') ?? '';
    return datesProblem(from, to, today) ? { id, from: addDays(today, -13), to: today } : { id, from, to };
  }
  return { id: 'semana', from: addDays(today, -6), to: today };
}

/** As many days, right before: what a period is compared with. */
export const before = ({ from, to }: Period): { from: string; to: string } => ({ from: addDays(from, -daysOf({ from, to })), to: addDays(from, -1) });

/** Points of percentage that make a difference worth telling. */
const DIFFERENT = 2;

export function compare(now: number | null, then: number | null): 'better' | 'worse' | 'same' | null {
  if (now === null || then === null) return null;
  if (now - then >= DIFFERENT) return 'better';
  return then - now >= DIFFERENT ? 'worse' : 'same';
}

const TYPES: Record<number, ReportCreate['period_type']> = { 1: 'day', 7: 'week', 30: 'month' };

/** What the API needs to make a report of these days. */
export const reportFor = (from: string, to: string): ReportCreate => ({ period_type: TYPES[daysOf({ from, to })] ?? 'custom', start_date: from, end_date: to });
