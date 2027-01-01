import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, expect, test, vi } from 'vitest';

import { api, ApiError } from '../api/client';
import type { AcceptedCareInvite, AlertPage, ClinicalRecord, ClinicalReport, ClinicianPatientList, FollowedPatientList, GlucoseReading, GlucoseReadingPage, IrisMessage, Meal, Me, PatientDashboard, Patient, ReportPage } from '../api/types';
import type { Consultation, Conversation, Message } from '../features/telemedicine/api';
import { addDays, DAY, dayOf, HOUR, MINUTE } from '../lib/dates';
import { change, readDb, resetDb } from './db';
import { handlers } from './handlers';
import { DEMO_CODES, joaquim, manuel, maria, type AccountKey } from './people';
import { demoSession } from './signIn';
import { predictionOf, readingsOf } from './simulator';
import { visitsOf } from './visits';

const server = setupServer(...handlers);
beforeAll(() => server.listen({ onUnhandledFrame: 'error' }));
afterAll(() => server.close());
beforeEach(resetDb);
afterEach(() => void vi.useRealTimers());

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

type List<T> = { items: T[] };

test('whatever the day, every patient of Ana has a consultation coming and two behind', () => {
  for (const day of ['2026-12-30', '2027-01-02', '2027-01-13', '2027-03-28']) {
    vi.setSystemTime(`${day}T12:00:00Z`);
    resetDb();
    const { assignments } = readDb();
    const visits = visitsOf(readDb(), Date.now());
    for (const { id } of assignments) expect(visits.filter((v) => v.assignment_id === id).map((v) => v.status)).toEqual(['completed', 'completed', 'scheduled']);
  }
});

test('the consultation that Manuel books is in the agenda of Ana, and its hour is no longer free', async () => {
  const [patient, clinician] = [await as('manuel'), await as('ana')];
  const { professional_id } = (await patient.get<List<Conversation>>('/v1/me/conversations')).items[0]!;
  const slots = async (day: string) => (await patient.get<List<string>>(`/v1/me/teleconsultations/slots?professional_id=${professional_id}&date=${day}`)).items;
  // Four days from now, or the Monday after it.
  const day = [4, 5, 6].map((n) => addDays(dayOf(Date.now()), n)).find((d) => ![0, 6].includes(new Date(d).getUTCDay()))!;
  const [at] = await slots(day);
  const booking = { professional_id, scheduled_at: at };

  const booked = await patient.send<Consultation>('POST', '/v1/me/teleconsultations', booking);
  expect(booked).toMatchObject({ my_role: 'patient', status: 'scheduled', join_url: null, clinical_notes: null });
  expect(await slots(day)).not.toContain(at);
  expect(await failure(patient.send('POST', '/v1/me/teleconsultations', booking))).toEqual([409, 'slot_taken']);

  await clinician.send('PATCH', `/v1/teleconsultations/${booked.id}`, { clinical_notes: 'Trazer o registo das refeições.' });
  expect(await failure(clinician.send('PATCH', `/v1/teleconsultations/${booked.id}`, { status: 'completed' }))).toEqual([409, 'invalid_state']); // too early
  expect(await failure(patient.send('PATCH', `/v1/teleconsultations/${booked.id}`, { clinical_notes: null }))).toEqual([404, 'not_found']);
  const mine = async () => (await patient.get<List<Consultation>>('/v1/me/teleconsultations')).items.find((c) => c.id === booked.id);
  expect(await mine()).toMatchObject({ clinical_notes: 'Trazer o registo das refeições.' });

  await patient.send('POST', `/v1/teleconsultations/${booked.id}/cancel`);
  expect(await mine()).toMatchObject({ status: 'cancelled' });
  expect(await slots(day)).toContain(at);
});

test('a patient books in the next 4 weeks, and has at most 3 consultations to come', async () => {
  const patient = await as('manuel');
  const { professional_id } = (await patient.get<List<Conversation>>('/v1/me/conversations')).items[0]!;
  const slots = async (day: string) => (await patient.get<List<string>>(`/v1/me/teleconsultations/slots?professional_id=${professional_id}&date=${day}`)).items;
  const weekday = (from: number) => [0, 1, 2].map((n) => addDays(dayOf(Date.now()), from + n)).find((d) => ![0, 6].includes(new Date(d).getUTCDay()))!;
  expect(await slots(weekday(29))).toEqual([]);

  const ahead = async () => (await patient.get<List<Consultation>>(`/v1/me/teleconsultations?from=${new Date().toISOString()}`)).items.filter((c) => c.status === 'scheduled').length;
  const free = await slots(weekday(10));
  const book = (at?: string) => patient.send<Consultation>('POST', '/v1/me/teleconsultations', { professional_id, scheduled_at: at });
  while ((await ahead()) < 3) await book(free.shift());
  expect(await failure(book(free.shift()))).toEqual([409, 'consultation_limit_reached']);
});

test('the link of the video is only there while the room is open', async () => {
  const { get } = await as('manuel');
  const next = () => get<List<Consultation>>('/v1/me/teleconsultations').then(({ items }) => items.at(-1)!);
  const { join_opens_at } = await next();
  vi.setSystemTime(Date.parse(join_opens_at) - 1000);
  expect((await next()).join_url).toBeNull();
  vi.setSystemTime(join_opens_at);
  expect((await next()).join_url).toMatch(/^https:/);
});

test('a message is new until the other side opens the conversation', async () => {
  const [patient, clinician] = [await as('manuel'), await as('ana')];
  const reports = await patient.get<ReportPage>('/v1/me/reports');
  const { id } = (await patient.get<List<Conversation>>('/v1/me/conversations')).items[0]!;
  const forAna = async () => (await clinician.get<List<Conversation>>('/v1/me/conversations')).items.find((c) => c.id === id)!;
  expect((await forAna()).unread_count).toBe(0);

  const sent = await patient.send<Message>('POST', `/v1/conversations/${id}/messages`, { body: ' Segue o relatório. ', attached_report_id: reports.items[0]!.id });
  expect(sent).toMatchObject({ body: 'Segue o relatório.', sender_role: 'patient', attached_report: { id: reports.items[0]!.id } });
  expect(await forAna()).toMatchObject({ unread_count: 1, last_message: { id: sent.id } });
  await clinician.send('POST', `/v1/conversations/${id}/read`);
  expect((await forAna()).unread_count).toBe(0);
  expect(await patient.get(`/v1/conversations/${id}/messages?after=${sent.id}`)).toEqual({ items: [], has_more: false, read_up_to: sent.sent_at });

  // Without its report, the message stays and says that there was one.
  await patient.send('DELETE', `/v1/me/reports/${reports.items[0]!.id}`);
  expect((await forAna()).last_message).toMatchObject({ attachment_type: 'clinical_report_pdf', attached_report: null });
});

test('when Manuel ends the follow-up, he keeps the conversation and Ana loses it', async () => {
  const [patient, clinician] = [await as('manuel'), await as('ana')];
  const { id } = (await patient.get<List<Conversation>>('/v1/me/conversations')).items[0]!;
  await patient.send('POST', `/v1/assignments/${id}/end`);
  expect((await patient.get<List<Conversation>>('/v1/me/conversations')).items).toMatchObject([{ id, active: false }]);
  expect(await failure(patient.send('POST', `/v1/conversations/${id}/messages`, { body: 'Olá' }))).toEqual([409, 'invalid_state']);
  expect(await failure(clinician.get(`/v1/conversations/${id}/messages`))).toEqual([404, 'not_found']);
  expect((await patient.get<List<Consultation>>('/v1/me/teleconsultations')).items.at(-1)).toMatchObject({ status: 'cancelled' });
});

test('Iris knows when the next consultation is', async () => {
  vi.setSystemTime('2026-12-30T15:00:00Z');
  const { send } = await as('manuel');
  expect(await send<IrisMessage>('POST', '/v1/me/iris/messages', { question: 'Quando é a minha consulta?', language: 'pt' })).toMatchObject({
    answer: 'A sua próxima consulta é no dia 31 de dezembro, às 10:00, por vídeo.',
  });
});

test('the panel can make the server fail', async () => {
  const { get } = await as('manuel');
  change((db) => (db.network = 'error'));
  expect(await failure(get('/v1/me'))).toEqual([500, 'internal_error']);
});
