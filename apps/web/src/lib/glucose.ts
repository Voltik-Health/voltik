// The clinical rules of the Android app (domain/Clinical.kt and domain/Features.kt),
// so that the two say the same about the same values. They only describe: none of
// them ever says what to take.
import type { Alert, Device, GlucoseLimits, GlucosePrediction, GlucoseRangeStatus, GlucoseReading, GlucoseSnapshot } from '../api/types';
import { daysBetween, dayOf, HOUR, MINUTE } from './dates';

/** A value older than this is out of date, and is never shown as fine. */
export const STALE_AFTER = 10 * MINUTE;
/** A dangerous finger-prick stays on the screen this long, unless another one is made. */
const HOLD_PRICK_FOR = HOUR;
/** A forecast is shown for this long after it was made. */
const FORECAST_FRESH_FOR = 15 * MINUTE;
/** A predicted low is about the next half hour: after that it is history. */
const PREDICTED_ALERT_FOR = 30 * MINUTE;

/** What the API takes as a finger-prick, in mg/dL. */
export const LOWEST_VALUE = 20;
export const HIGHEST_VALUE = 550;

export type GlucoseState = GlucoseRangeStatus | 'stale';
type Value = { value_mg_dl: number; measured_at: string };

const age = (at: string, now: number) => now - Date.parse(at);

/** Compares a value with the person's own limits, as the API does (domain/followed.go). */
export function classify(value: number, limits: GlucoseLimits): GlucoseRangeStatus {
  if (value <= limits.critical_low_mg_dl) return 'critical_low';
  if (value >= limits.critical_high_mg_dl) return 'critical_high';
  if (value < limits.target_min_mg_dl) return 'low';
  if (value > limits.target_max_mg_dl) return 'high';
  return 'in_range';
}

/** The state of the last value. Without one, or with an old one, it is 'stale': never green for data we do not have. */
export function stateOf(last: Value | null | undefined, limits: GlucoseLimits, now: number): GlucoseState {
  if (!last || age(last.measured_at, now) > STALE_AFTER) return 'stale';
  return classify(last.value_mg_dl, limits);
}

/** The same for someone who is followed: the API already compared the value with their own limits. */
export const snapshotState = (last: GlucoseSnapshot | null, now: number): GlucoseState =>
  last === null || age(last.measured_at, now) > STALE_AFTER ? 'stale' : last.range_status;

export const isLow = (state: GlucoseState) => state === 'low' || state === 'critical_low';
export const isHigh = (state: GlucoseState) => state === 'high' || state === 'critical_high';

/**
 * The last finger-prick, while it asks for care: low or very high, up to an hour
 * ago, with none after it. A sensor runs minutes behind the blood, so its next
 * value, however good it looks, does not take this one away.
 */
export function heldPrick(readings: GlucoseReading[], limits: GlucoseLimits, now: number): GlucoseReading | null {
  const last = readings
    .filter((r) => r.source === 'manual_fingerstick' && Date.parse(r.measured_at) <= now)
    .reduce<GlucoseReading | null>((a, b) => (a && a.measured_at > b.measured_at ? a : b), null);
  if (!last || age(last.measured_at, now) >= HOLD_PRICK_FOR) return null;
  const dangerous = last.value_mg_dl < limits.target_min_mg_dl || last.value_mg_dl >= limits.critical_high_mg_dl;
  return dangerous ? last : null;
}

/** The hour a forecast is for. */
export const forecastTime = (p: GlucosePrediction): number => Date.parse(p.based_on_measured_at) + p.horizon_minutes * MINUTE;

/**
 * The forecast, if it can be shown: made less than 15 minutes ago and not proved
 * wrong by a finger-prick out of range that came after the values behind it.
 */
export function currentForecast(
  forecast: GlucosePrediction | null | undefined,
  last: GlucoseReading | null | undefined,
  limits: GlucoseLimits,
  now: number,
): GlucosePrediction | null {
  if (!forecast || age(forecast.created_at, now) >= FORECAST_FRESH_FOR) return null;
  const contradicted =
    last?.source === 'manual_fingerstick' &&
    last.measured_at > forecast.based_on_measured_at &&
    (last.value_mg_dl < limits.target_min_mg_dl || last.value_mg_dl > limits.target_max_mg_dl);
  return contradicted ? null : forecast;
}

export type ForecastAdvice = 'may_drop' | 'may_rise' | 'stays_in_range' | null;

/** What a forecast says besides its number. It looks at the whole interval, and never tells someone who is low that all is well. */
export function forecastAdvice(p: GlucosePrediction, state: GlucoseState, limits: GlucoseLimits): ForecastAdvice {
  if (isLow(state)) return null;
  if (p.predicted_risk === 'imminent_hypoglycemia' || p.ci_low_mg_dl < limits.target_min_mg_dl) return 'may_drop';
  if (isHigh(state)) return null;
  if (p.ci_high_mg_dl > limits.target_max_mg_dl) return 'may_rise';
  return state === 'in_range' && p.predicted_risk === 'none' ? 'stays_in_range' : null;
}

const SEVERITY = { info: 0, warning: 1, critical: 2 };

/** The alert to show first: the most severe, then the newest. Information never pops up. */
export function mostUrgent(alerts: Alert[], now: number): Alert | null {
  const waiting = alerts
    .filter((a) => a.ack_status === 'pending' && a.severity !== 'info')
    .filter((a) => a.alert_type !== 'predicted_low' || age(a.triggered_at, now) < PREDICTED_ALERT_FOR)
    .toSorted((a, b) => SEVERITY[b.severity] - SEVERITY[a.severity] || b.triggered_at.localeCompare(a.triggered_at));
  return waiting[0] ?? null;
}

// ---------- the sensor ----------

/** The name of the simulated sensor: the API sends a value every 5 minutes for a sensor with it. Never in production. */
export const SIMULATOR = 'Voltik CGM simulator';

/** 'delayed' and 'signed_out' are of a Dexcom account (DVT-85), whose values are always about 3 hours old. */
export type SensorState = 'none' | 'connected' | 'warming_up' | 'waiting' | 'lost' | 'ended' | 'delayed' | 'signed_out';

/** The sensor in use, or the last one that reached its end. One that was changed for another is only history. */
export function currentSensor(devices: Device[]): Device | null {
  const sensors = devices.filter((d) => d.device_type === 'cgm_sensor' && d.connection_status !== 'replaced');
  const inUse = sensors.filter((d) => d.connection_status !== 'expired');
  return (inUse.length ? inUse : sensors).toSorted((a, b) => b.created_at.localeCompare(a.created_at))[0] ?? null;
}

/** 'connected' needs a recent value: a sensor that says it is on and sends nothing is not fine. */
export function sensorState(sensor: Device | null, lastFromSensor: string | null, now: number): SensorState {
  if (!sensor) return 'none';
  if (sensor.connected_account) return sensor.connection_status === 'disconnected' ? 'signed_out' : 'delayed';
  if (sensor.connection_status === 'expired') return 'ended';
  if (sensor.connection_status === 'warming_up') return 'warming_up';
  const recent = lastFromSensor !== null && age(lastFromSensor, now) <= STALE_AFTER;
  if (sensor.connection_status === 'active' && recent) return 'connected';
  if (sensor.sensor_expires_at && Date.parse(sensor.sensor_expires_at) <= now) return 'ended';
  return sensor.last_synced_at || lastFromSensor ? 'lost' : 'waiting';
}

/** Days until the sensor has to be changed; negative when the date has passed. */
export const daysToChange = (sensor: Device, now: number): number | null =>
  sensor.sensor_expires_at ? daysBetween(dayOf(now), dayOf(sensor.sensor_expires_at)) : null;

/** Everything that the pages say about the sensor. The latest value only counts if it is its own: not a finger-prick, nor the sensor before. */
export function sensorInfo(devices: Device[], latest: GlucoseReading | null | undefined, now: number) {
  const sensor = currentSensor(devices);
  // Of an account, the last sync says when Voltik asked and not when a value was measured.
  const last = sensor && latest?.device_id === sensor.id ? latest.measured_at : sensor?.connected_account ? null : (sensor?.last_synced_at ?? null);
  const state = sensorState(sensor, last, now);
  return { sensor, state, last, days: sensor && state !== 'ended' ? daysToChange(sensor, now) : null };
}
