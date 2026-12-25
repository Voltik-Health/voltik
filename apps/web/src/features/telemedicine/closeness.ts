import type { Consultation } from './api';

const WEEK = 7 * 24 * 60;

/** How closed the ring is: a little a week before, half an hour or so before, whole when the room opens. */
export function closeness(c: Consultation, now: number): number {
  const left = Math.max(0, Date.parse(c.join_opens_at) - now) / 60_000;
  return Math.max(0.06, 1 - Math.log1p(left) / Math.log1p(WEEK));
}
