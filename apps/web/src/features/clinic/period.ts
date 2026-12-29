import { addDays } from '../../lib/dates';
import { datesProblem } from '../history/period';

/** What a clinician can choose: the last days, or two dates. */
export const CHOICES = ['7', '14', '30', 'datas'] as const;
export type Choice = (typeof CHOICES)[number];
/** Whole days, both ends included, as 'YYYY-MM-DD'. */
export type Days = { id: Choice; from: string; to: string };

/**
 * The days that the address asks for: `?dias=30`, or `?dias=datas&de=…&ate=…`. Without
 * it, the last 14. They end yesterday: today is not over, and would weigh as if it were.
 */
export function daysFrom(params: URLSearchParams, today: string): Days {
  const id = CHOICES.find((choice) => choice === params.get('dias')) ?? '14';
  const from = params.get('de') ?? '';
  const to = params.get('ate') ?? '';
  if (id === 'datas' && !datesProblem(from, to, today)) return { id, from, to };
  return { id, from: addDays(today, id === 'datas' ? -14 : -Number(id)), to: addDays(today, -1) };
}
