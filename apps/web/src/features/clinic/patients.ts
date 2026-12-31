// Which patients a clinician looks at first, and why: the rules of the Android app (domain/Features.kt).
import type { ClinicianPatient } from '../../api/types';
import { isLow, snapshotState } from '../../lib/glucose';
import { plain } from '../../lib/names';

/** Less than 4% of the time below 70 mg/dL is the goal of the international consensus (Battelino et al., 2019). */
export const TIME_BELOW_GOAL = 4;

// The most serious first. Each one is a fact of the person's own numbers, in a column of the table.
const REASONS = ['low_now', 'very_high_now', 'pending_alerts', 'critical_week', 'time_below'] as const;
type Reason = (typeof REASONS)[number];

export function reasonToLook(patient: ClinicianPatient, now: number): Reason | null {
  const state = snapshotState(patient.latest_glucose, now);
  if (isLow(state)) return 'low_now';
  if (state === 'critical_high') return 'very_high_now';
  if (patient.pending_alerts > 0) return 'pending_alerts';
  if (patient.critical_alerts_7d > 0) return 'critical_week';
  return (patient.time_below_range_percent ?? 0) >= TIME_BELOW_GOAL ? 'time_below' : null;
}

/** Whoever needs a look first, and then everyone else; inside each group, more time below range and then the name. */
export function inOrder(patients: ClinicianPatient[], now: number) {
  const rank = (p: ClinicianPatient) => {
    const reason = reasonToLook(p, now);
    return reason ? REASONS.indexOf(reason) : REASONS.length;
  };
  const below = (p: ClinicianPatient) => p.time_below_range_percent ?? 0;
  const sorted = patients.toSorted((a, b) => rank(a) - rank(b) || below(b) - below(a) || a.full_name.localeCompare(b.full_name, 'pt'));
  return { first: sorted.filter((p) => reasonToLook(p, now)), others: sorted.filter((p) => !reasonToLook(p, now)) };
}

// As they are in the address of the page: ?ver=alertas
export const FILTERS = ['todos', 'alertas', 'fora'] as const;
export type Filter = (typeof FILTERS)[number];

/** An old value says nothing about now, so it is not "out of range". */
const passes: Record<Filter, (patient: ClinicianPatient, now: number) => boolean> = {
  todos: () => true,
  alertas: (p) => p.pending_alerts > 0,
  fora: (p, now) => !['in_range', 'stale'].includes(snapshotState(p.latest_glucose, now)),
};

export const matching = (patients: ClinicianPatient[], filter: Filter, name: string, now: number) =>
  patients.filter((p) => passes[filter](p, now) && plain(p.full_name).includes(plain(name.trim())));
