import { setupServer } from 'msw/node';
import { afterAll, beforeAll, beforeEach, expect, test } from 'vitest';

import { api, ApiError } from '../api/client';
import type { AcceptedCareInvite, AlertPage, ClinicalRecord, ClinicalReport, ClinicianPatientList, FollowedPatientList, GlucoseReading, GlucoseReadingPage, Meal, Me, PatientDashboard, Patient } from '../api/types';
import { DAY, dayOf, HOUR, MINUTE } from '../lib/dates';
import { change, readDb, resetDb } from './db';
import { handlers } from './handlers';
import { DEMO_CODES, joaquim, manuel, maria, type AccountKey } from './people';
import { demoSession } from './signIn';
import { predictionOf, readingsOf } from './simulator';

const server = setupServer(...handlers);
beforeAll(() => server.listen({ onUnhandledFrame: 'error' }));
afterAll(() => server.close());
beforeEach(resetDb);

/** Signs in as someone of the demo and gives back how to ask for things. */
async function as(key: AccountKey) {
  const { access_token } = await demoSession(key);
  const request = (path: string, init: RequestInit = {}) => fetch(path, { ...init, headers: { ...init.headers, Authorization: `Bearer ${access_token}` } });
  return {
    get: <T>(path: string) => api<T>(request, path),
    send: <T>(method: 'POST' | 'PUT' | 'PATCH' | 'DELETE', path: string, body?: object) => api<T>(request, path, { method, body }),
  };
}

const failure = (promise: Promise<unknown>) => promise.then(() => null, (error: unknown) => (error instanceof ApiError ? [error.status, error.code] : error));

test('the simulated sensor has 30 days of readings, one every 5 minutes, always the same', () => {
  const now = Date.now();
  const points = readingsOf(readDb(), manuel, now - 30 * DAY, now, now);
  expect(points.length).toBeGreaterThan(30 * 288 * 0.95);
  expect(points.every(({ value }) => value >= 42 && value <= 320)).toBe(true);
  expect(readingsOf(readDb(), manuel, now - 30 * DAY, now, now)).toEqual(points);
});

test('what the panel picks shows in the next reading, in the forecast and in the alerts', async () => {
  const { get } = await as('manuel');
  change((db) => (db.situation = { patientId: manuel.id, kind: 'low', since: Date.now() }));
  expect((await get<GlucoseReading>('/v1/me/glucose-readings/latest')).value_mg_dl).toBeLessThan(70);
  expect((await get<AlertPage>('/v1/me/alerts?ack_status=pending')).items[0]).toMatchObject({ alert_type: 'critical_low', severity: 'critical' });

  const since = Date.now() - 6 * MINUTE;
  change((db) => (db.situation = { patientId: manuel.id, kind: 'falling', since }));
  expect(predictionOf(readDb(), manuel)?.predicted_risk).toBe('imminent_hypoglycemia');
});

test('a sensor without a signal stops sending readings and has no forecast', async () => {
  const { get } = await as('manuel');
  change((db) => (db.situation = { patientId: manuel.id, kind: 'silent', since: Date.now() - 10 * MINUTE }));
  const last = await get<GlucoseReading>('/v1/me/glucose-readings/latest');
  expect(Date.now() - Date.parse(last.measured_at)).toBeGreaterThan(20 * MINUTE);
  expect(await get('/v1/me/predictions/latest')).toBeNull();
});

test('a meal that is logged raises the glucose afterwards', async () => {
  const { send } = await as('manuel');
  const at = Date.now() - 2 * HOUR;
  const after = () => readingsOf(readDb(), manuel, at + 50 * MINUTE, at + 70 * MINUTE).map((p) => p.value);
  const before = after();
  const meal = await send<Meal>('POST', '/v1/me/meals', { meal_type: 'snack', status: 'eaten', eaten_at: new Date(at).toISOString(), total_carbs_g: 60, idempotency_key: 'a' });
  expect(meal).toMatchObject({ total_carbs_g: 60, meal_date: dayOf(at) });
  expect(after()[0]).toBeGreaterThan(before[0]!);
  // The same tap sent twice is one meal.
  expect(await send<Meal>('POST', '/v1/me/meals', { meal_type: 'snack', status: 'eaten', total_carbs_g: 60, idempotency_key: 'a' })).toMatchObject({ id: meal.id });
});

test('whoever only gets the alerts sees no values', async () => {
  const { get } = await as('ines');
  const { items } = await get<FollowedPatientList>('/v1/caregiving/patients');
  expect(items.map((f) => f.permission_level).sort()).toEqual(['alerts_and_values', 'alerts_only', 'full_access']);
  expect(items.find((f) => f.patient_id === joaquim.id)).toMatchObject({ latest_glucose: null, recent_series: null });

  const dashboard = await get<PatientDashboard>(`/v1/patients/${joaquim.id}/dashboard`);
  expect(dashboard).toMatchObject({ glucose_series: null, limits: null, latest_prediction: null, meals: null });
  expect(dashboard.alerts.every((a) => a.source_value_mg_dl === null)).toBe(true);
  expect(await failure(get(`/v1/patients/${maria.id}/reports`))).toEqual([404, 'not_found']);
});

test('an invite code works once, and makes a caregiver of whoever uses it', async () => {
  const { get, send } = await as('nova');
  const typed = DEMO_CODES.invite.toLowerCase().replace(/^(.{4})/, '$1-');
  expect(await send<AcceptedCareInvite>('POST', '/v1/care-invites/accept', { code: typed })).toMatchObject({ patient_full_name: 'Teresa Lopes' });
  expect((await get<Me>('/v1/me')).profile_types).toEqual(['caregiver']);
  expect(await failure(send('POST', '/v1/care-invites/accept', { code: DEMO_CODES.invite }))).toEqual([404, 'invite_not_found']);
});

test('the clinician sees her patients, and the numbers of a report are those of the readings', async () => {
  const { get, send } = await as('ana');
  const { items } = await get<ClinicianPatientList>('/v1/professional/patients');
  expect(items).toHaveLength(6);
  expect((await get<ClinicalRecord>(`/v1/patients/${manuel.id}/clinical-record`)).stats.coverage_percent).toBeGreaterThan(70);

  const day = dayOf(Date.now() - 2 * DAY);
  const report = await send<ClinicalReport>('POST', `/v1/patients/${manuel.id}/reports`, { period_type: 'day', start_date: day, end_date: day });
  const { items: readings } = await (await as('manuel')).get<GlucoseReadingPage>(`/v1/me/glucose-readings?from=${encodeURIComponent(new Date(Date.parse(`${day}T00:00:00Z`)).toISOString())}&to=${encodeURIComponent(new Date(Date.parse(`${day}T00:00:00Z`) + DAY).toISOString())}`);
  const inRange = readings.filter((r) => r.value_mg_dl >= 70 && r.value_mg_dl <= 180).length;
  expect(report.time_in_range_percent).toBeCloseTo((100 * inRange) / readings.length, 0);
});

test('a new account becomes a patient, and connects the simulator', async () => {
  const { get, send } = await as('nova');
  expect(await failure(get('/v1/me/patient'))).toEqual([404, 'patient_profile_not_found']);
  await send<Patient>('POST', '/v1/me/patient', {
    birth_date: '1990-05-04', diabetes_type: 'type_1', target_min_mg_dl: 70, target_max_mg_dl: 180, critical_low_mg_dl: 55, critical_high_mg_dl: 250,
    consents: [{ consent_type: 'terms_of_service', document_version: '1.0' }, { consent_type: 'health_data_processing', document_version: '1.0' }],
  });
  expect(await get('/v1/me/glucose-readings/latest')).toBeNull();
  await send('POST', '/v1/me/devices', { device_type: 'cgm_sensor', brand_model: 'Voltik CGM simulator' });
  expect(await get<GlucoseReading>('/v1/me/glucose-readings/latest')).toMatchObject({ source: 'cgm_sensor' });
  expect(await failure(send('POST', '/v1/me/devices', { device_type: 'cgm_sensor', brand_model: 'Voltik CGM simulator' }))).toEqual([409, 'active_sensor_exists']);
});

test('limits out of order are refused with the field that is wrong', async () => {
  const { send } = await as('manuel');
  const error = await send('PATCH', '/v1/me/patient', { target_min_mg_dl: 200 }).catch((e: unknown) => e);
  expect(error).toMatchObject({ status: 400, code: 'validation_failed', details: [{ field: 'target_max_mg_dl' }] });
});

test('the panel can make the server fail', async () => {
  const { get } = await as('manuel');
  change((db) => (db.network = 'error'));
  expect(await failure(get('/v1/me'))).toEqual([500, 'internal_error']);
});
