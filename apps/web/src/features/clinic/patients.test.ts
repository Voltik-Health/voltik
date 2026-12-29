import { expect, test } from 'vitest';

import type { ClinicianPatient, GlucoseRangeStatus } from '../../api/types';
import { inOrder, matching, reasonToLook } from './patients';
import { daysFrom } from './period';

const now = Date.parse('2027-01-10T10:00:00Z');
const patient = (full_name: string, range_status: GlucoseRangeStatus = 'in_range', more: Partial<ClinicianPatient> = {}, minutes = 3): ClinicianPatient => ({
  assignment_id: full_name, patient_id: full_name, full_name, age: 58, diabetes_type: 'type_1', start_date: '2026-10-01',
  latest_glucose: { value_mg_dl: 110, trend: 'stable', measured_at: new Date(now - minutes * 60_000).toISOString(), range_status },
  time_in_range_percent: 80, time_below_range_percent: 1, critical_alerts_7d: 0, pending_alerts: 0, next_consultation_at: null, ...more,
});

const fine = patient('Bruno');
const high = patient('Carla', 'high');
const low = patient('Dora', 'low');
const veryHigh = patient('Eva', 'critical_high');
const alert = patient('Filipe', 'in_range', { pending_alerts: 1 });
const week = patient('Gil', 'in_range', { critical_alerts_7d: 2 });
const below = patient('Hélia', 'in_range', { time_below_range_percent: 4 });
const old = patient('Íris', 'low', {}, 45);
const all = [fine, high, below, week, alert, veryHigh, low, old];

test('the reason to look at someone is the most serious one', () => {
  expect(all.map((p) => reasonToLook(p, now))).toEqual([null, null, 'time_below', 'critical_week', 'pending_alerts', 'very_high_now', 'low_now', null]);
  expect(reasonToLook(patient('Ana', 'low', { pending_alerts: 3 }), now)).toBe('low_now');
  expect(reasonToLook(patient('Ana', 'in_range', { latest_glucose: null, time_below_range_percent: null }), now)).toBeNull();
});

test('whoever needs a look comes first, and the others by time below range and by name', () => {
  const { first, others } = inOrder(all, now);
  expect(first.map((p) => p.full_name)).toEqual(['Dora', 'Eva', 'Filipe', 'Gil', 'Hélia']);
  expect(others.map((p) => p.full_name)).toEqual(['Bruno', 'Carla', 'Íris']);
  expect(inOrder([fine, patient('Zé', 'in_range', { time_below_range_percent: 2 })], now).others.map((p) => p.full_name)).toEqual(['Zé', 'Bruno']);
});

test('an old value is not out of range now, and the search ignores accents and capitals', () => {
  expect(matching(all, 'fora', '', now).map((p) => p.full_name)).toEqual(['Carla', 'Eva', 'Dora']);
  expect(matching(all, 'alertas', '', now)).toEqual([alert]);
  expect(matching(all, 'todos', ' helia ', now)).toEqual([below]);
});

test('the days end yesterday, and wrong dates in the address fall back to the last 14', () => {
  const days = (address: string) => Object.values(daysFrom(new URLSearchParams(address), '2027-01-10'));
  expect(days('')).toEqual(['14', '2026-12-27', '2027-01-09']);
  expect(days('dias=30')).toEqual(['30', '2026-12-11', '2027-01-09']);
  expect(days('dias=5')).toEqual(['14', '2026-12-27', '2027-01-09']);
  expect(days('dias=datas&de=2026-12-01&ate=2027-01-10')).toEqual(['datas', '2026-12-01', '2027-01-10']);
  expect(days('dias=datas&de=2026-12-01&ate=2027-01-11')).toEqual(['datas', '2026-12-27', '2027-01-09']);
});
