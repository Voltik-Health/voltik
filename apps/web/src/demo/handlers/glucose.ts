// Readings, forecast, heart rate, alerts, metrics and devices of whoever is signed in.
import type { Alert, Device, DeviceCreate, GlucoseReading, GlucoseReadingPage, GlucoseSeries, ManualGlucoseReadingCreate, NightscoutSecret } from '../../api/types';
import { DAY, MINUTE } from '../../lib/dates';
import { SIMULATOR } from '../../lib/glucose';
import { alertsOf, pageOf } from '../alerts';
import { limitsOf, newDevice, type Db } from '../db';
import { activitiesOf, daysOf } from '../diary';
import type { Person } from '../people';
import { heartRateOf, latestOf, predictionOf, readingsOf, STEP } from '../simulator';
import { seriesOf, statsOf } from '../stats';
import { created, endpoint, invalid, mine, nothing, rangeOf, refuse } from './endpoint';

const sensorId = (db: Db, p: Person) => db.devices.findLast((d) => d.patient_id === p.id && d.brand_model === SIMULATOR)?.id ?? null;

const toReading = (db: Db, p: Person, at: number, value_mg_dl: number, trend: GlucoseReading['trend']): GlucoseReading => ({
  id: at / STEP, measured_at: new Date(at).toISOString(), value_mg_dl, trend, source: 'cgm_sensor', device_id: sensorId(db, p), signal_quality: null, idempotency_key: null,
  created_at: new Date(at).toISOString(),
});

/** The newest of the sensor and of what the person typed. */
export function latestReading(db: Db, p: Person, now: number): GlucoseReading | null {
  const point = latestOf(db, p, now);
  const sensor = point && toReading(db, p, point.at, point.value, point.trend);
  const typed = db.readings.filter((r) => r.patient_id === p.id).sort((a, b) => b.measured_at.localeCompare(a.measured_at))[0];
  return !sensor || (typed && typed.measured_at > sensor.measured_at) ? (typed ?? null) : sensor;
}

export function statsFor(db: Db, p: Person, from: number, to: number, now: number) {
  const active = daysOf(from, to - 1).flatMap((day) => activitiesOf(db, p, day, now)).reduce((sum, a) => sum + a.duration_minutes, 0);
  return statsOf(readingsOf(db, p, from, to, now), from, to, limitsOf(db, p.id), active, now);
}

export function seriesFor(db: Db, p: Person, from: number, to: number, search: URLSearchParams, now: number): GlucoseSeries {
  const resolution = search.get('resolution') === '1h' || (!search.get('resolution') && to - from > 7 * DAY) ? '1h' : '15m';
  return seriesOf(readingsOf(db, p, from, to, now), from, resolution);
}

/** Whoever may answer an alert: the person, or a caregiver with an active link. */
export function answerable(db: Db, people: Person[], id: string, now: number): Alert {
  for (const p of people) {
    const alert = alertsOf(db, p, now - 90 * DAY, now + 1, now).find((a) => a.id === id);
    if (alert) return alert;
  }
  throw refuse(404, 'not_found');
}

const manualReading = (db: Db, p: Person, id: string) => {
  const reading = db.readings.find((r) => r.patient_id === p.id && String(r.id) === id);
  if (!reading) throw refuse(403, 'reading_immutable');
  return reading;
};

const checkValue = (value: number) => {
  if (!(value >= 20 && value <= 550)) throw invalid('value_mg_dl', 'must be between 20 and 550');
};

const deviceOf = (db: Db, p: Person, id: string) => {
  const device = db.devices.find((d) => d.patient_id === p.id && d.id === id);
  if (!device) throw refuse(404, 'not_found');
  return device;
};

/** Adds a device. The simulated sensor fills the last 30 days at once, as in staging. */
function register(db: Db, p: Person, body: DeviceCreate, now: number): Device {
  const at = new Date(now).toISOString();
  const simulated = body.device_type === 'cgm_sensor' && body.brand_model === SIMULATOR;
  if (body.device_type === 'cgm_sensor') {
    db.sensors[p.id] = simulated ? { from: Math.min(db.sensors[p.id]?.from ?? Infinity, now - 30 * DAY), until: null } : { from: db.sensors[p.id]?.from ?? now, until: now };
    if (simulated && db.situation.patientId !== p.id) db.situation = { patientId: p.id, kind: 'normal', since: 0 };
  }
  const device = newDevice(p.id, body.device_type, body.brand_model, {
    created_at: at, updated_at: at, serial_or_mac: body.serial_or_mac ?? null, first_reading_at: simulated ? at : null, connection_status: simulated || body.device_type !== 'cgm_sensor' ? 'active' : 'warming_up',
  });
  db.devices.push(device);
  return device;
}

export const glucoseHandlers = [
  endpoint('get', '/v1/me/glucose-readings/latest', ({ db, me, now }) => latestReading(db, mine(db, me), now) ?? nothing()),
  endpoint('get', '/v1/me/glucose-readings/series', ({ db, me, search, now }) => {
    const p = mine(db, me);
    return seriesFor(db, p, ...rangeOf(search, now), search, now);
  }),
  endpoint('get', '/v1/me/glucose-readings', ({ db, me, search, now }): GlucoseReadingPage => {
    const p = mine(db, me);
    const [from, to] = rangeOf(search, now);
    const typed = db.readings.filter((r) => r.patient_id === p.id && Date.parse(r.measured_at) >= from && Date.parse(r.measured_at) < to);
    const items = [...readingsOf(db, p, from, to, now).map((point) => toReading(db, p, point.at, point.value, 'unknown')), ...typed].sort((a, b) => a.measured_at.localeCompare(b.measured_at));
    const start = Number(search.get('cursor') ?? 0);
    const limit = Number(search.get('limit') ?? 1000);
    return { items: items.slice(start, start + limit), next_cursor: items.length > start + limit ? String(start + limit) : null };
  }),
  endpoint<ManualGlucoseReadingCreate>('post', '/v1/me/glucose-readings', ({ db, me, body, now }) => {
    const p = mine(db, me);
    checkValue(body.value_mg_dl);
    const known = db.readings.find((r) => r.idempotency_key === body.idempotency_key);
    if (known) return known;
    const reading = { ...toReading(db, p, Date.parse(body.measured_at), body.value_mg_dl, 'unknown'), id: now, patient_id: p.id, source: 'manual_fingerstick' as const, device_id: null, idempotency_key: body.idempotency_key };
    db.readings.push(reading);
    return created(reading);
  }),
  endpoint<{ value_mg_dl?: number; measured_at?: string }>('patch', '/v1/me/glucose-readings/{reading_id}', ({ db, me, params, body }) => {
    const reading = manualReading(db, mine(db, me), params.reading_id!);
    if (body.value_mg_dl !== undefined) checkValue(body.value_mg_dl);
    return Object.assign(reading, body);
  }),
  endpoint('delete', '/v1/me/glucose-readings/{reading_id}', ({ db, me, params }) => {
    const reading = manualReading(db, mine(db, me), params.reading_id!);
    db.readings = db.readings.filter((r) => r !== reading);
    return nothing();
  }),

  endpoint('get', '/v1/me/predictions/latest', ({ db, me, now }) => predictionOf(db, mine(db, me), now) ?? nothing()),
  endpoint('get', '/v1/me/heart-rate/latest', ({ db, me, now }) => {
    const p = mine(db, me);
    return heartRateOf(db, p, now - 30 * MINUTE, now, now).at(-1) ?? nothing();
  }),
  endpoint('get', '/v1/me/heart-rate', ({ db, me, search, now }) => ({ items: heartRateOf(db, mine(db, me), ...rangeOf(search, now), now), next_cursor: null })),
  endpoint('get', '/v1/me/stats', ({ db, me, search, now }) => statsFor(db, mine(db, me), ...rangeOf(search, now), now)),

  endpoint('get', '/v1/me/alerts', ({ db, me, search, now }) => {
    const p = mine(db, me);
    const [from, to] = rangeOf(search, now + 1, 30);
    return pageOf(alertsOf(db, p, from, to, now), search);
  }),

  endpoint('get', '/v1/me/devices', ({ db, me, now }) => {
    const p = mine(db, me);
    const last = latestOf(db, p, now);
    const items = db.devices
      .filter((d) => d.patient_id === p.id)
      .map((d): Device => {
        if (d.connection_status === 'replaced') return d;
        if (d.brand_model !== SIMULATOR) return { ...d, last_synced_at: d.device_type === 'cgm_sensor' ? null : new Date(now - 3 * MINUTE).toISOString() };
        const silent = !last || now - last.at > 20 * MINUTE;
        return { ...d, last_synced_at: last ? new Date(last.at).toISOString() : null, connection_status: silent ? 'disconnected' : 'active' };
      });
    return { items };
  }),
  endpoint<DeviceCreate>('post', '/v1/me/devices', ({ db, me, body, now }) => {
    const p = mine(db, me);
    const inUse = db.devices.some((d) => d.patient_id === p.id && d.device_type === 'cgm_sensor' && d.connection_status !== 'replaced');
    if (body.device_type === 'cgm_sensor' && inUse) throw refuse(409, 'active_sensor_exists');
    return created(register(db, p, body, now));
  }),
  endpoint<DeviceCreate>('post', '/v1/me/devices/{device_id}/replace', ({ db, me, params, body, now }) => {
    const p = mine(db, me);
    const old = deviceOf(db, p, params.device_id!);
    if (old.connection_status === 'replaced') throw refuse(409, 'invalid_state');
    old.connection_status = 'replaced';
    return created(register(db, p, body, now));
  }),
  endpoint('delete', '/v1/me/devices/{device_id}', ({ db, me, params, now }) => {
    const p = mine(db, me);
    const device = deviceOf(db, p, params.device_id!);
    if (device.brand_model === SIMULATOR) db.sensors[p.id] = { from: db.sensors[p.id]?.from ?? 0, until: now };
    db.devices = db.devices.filter((d) => d !== device);
    return nothing();
  }),
  endpoint('post', '/v1/me/devices/{device_id}/nightscout-secret', ({ db, me, params, now }): NightscoutSecret => {
    deviceOf(db, mine(db, me), params.device_id!);
    return { nightscout_url: `${location.origin}/v1/nightscout`, api_secret: 'demo-only-this-is-not-a-real-secret', created_at: new Date(now).toISOString() };
  }),
];
