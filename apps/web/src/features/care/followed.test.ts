import { expect, test } from 'vitest';

import type { FollowedPatient } from '../../api/types';
import { firstWhoNeeds, isSilent, needsLook } from './followed';

const now = Date.parse('2027-01-10T10:00:00Z');
const person = (full_name: string, more: Partial<FollowedPatient> = {}, minutes = 3): FollowedPatient => ({
  link_id: full_name, patient_id: full_name, full_name, permission_level: 'full_access', linked_at: '2026-10-01T10:00:00Z',
  latest_glucose: { value_mg_dl: 110, trend: 'stable', measured_at: new Date(now - minutes * 60_000).toISOString(), range_status: 'in_range' },
  recent_series: [], connected_account: null, pending_alerts: 0, pending_critical_alerts: 0, ...more,
});

const fine = person('Bruno');
const high = person('Carla', { latest_glucose: { ...fine.latest_glucose!, range_status: 'high' } });
const old = person('Dora', {}, 45);
const alert = person('Eva', { pending_alerts: 1 });
const critical = person('Zé', { pending_alerts: 1, pending_critical_alerts: 1 });
const onlyAlerts = person('Abel', { permission_level: 'alerts_only', latest_glucose: null, recent_series: null });

test('an alert to see or a value out of range needs a look', () => {
  expect([fine, high, old, alert, critical, onlyAlerts].map((p) => needsLook(p, now))).toEqual([false, true, false, true, true, false]);
});

test('an old value says nothing, and who shares only the alerts is not silent', () => {
  expect([fine, old, onlyAlerts, person('Rui', { latest_glucose: null })].map((p) => isSilent(p, now))).toEqual([false, true, false, true]);
});

test('puts the most serious first, then who has no recent value, then by name', () => {
  const names = firstWhoNeeds([fine, onlyAlerts, old, alert, high, critical], now).map((p) => p.full_name);
  expect(names).toEqual(['Zé', 'Carla', 'Eva', 'Dora', 'Abel', 'Bruno']);
});
