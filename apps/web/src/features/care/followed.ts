// Whom a caregiver looks at first: the rules of the Android app (domain/Care.kt).
import type { FollowedPatient } from '../../api/types';
import { snapshotState } from '../../lib/glucose';

/** Who shares only the alerts has no value here, which is not the same as having none. */
export const seesValues = (person: Pick<FollowedPatient, 'permission_level'>) => person.permission_level !== 'alerts_only';

/** An alert that nobody saw yet, or a value out of their range. */
export function needsLook(person: FollowedPatient, now: number): boolean {
  const state = snapshotState(person.latest_glucose, now);
  return person.pending_alerts > 0 || (seesValues(person) && state !== 'stale' && state !== 'in_range');
}

/** Nothing recent says how they are. It is never told as "Está tudo bem". */
export const isSilent = (person: FollowedPatient, now: number) => seesValues(person) && snapshotState(person.latest_glucose, now) === 'stale';

/** The most serious first, and then by name. */
export function firstWhoNeeds(people: FollowedPatient[], now: number): FollowedPatient[] {
  const rank = (p: FollowedPatient) => (p.pending_critical_alerts > 0 ? 4 : 0) + (needsLook(p, now) ? 2 : 0) + (isSilent(p, now) ? 1 : 0);
  return people.toSorted((a, b) => rank(b) - rank(a) || a.full_name.localeCompare(b.full_name, 'pt'));
}
