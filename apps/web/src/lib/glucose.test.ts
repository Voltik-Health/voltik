// The same cases as the tests of the Android app and of the API (TestRangeStatus),
// so the three agree on what is low, what is old and when a forecast is shown.
import { describe, expect, it } from 'vitest';

import type { Alert, Device, GlucosePrediction, GlucoseReading } from '../api/types';
import { MINUTE } from './dates';
import { classify, currentForecast, currentSensor, forecastAdvice, heldPrick, mostUrgent, sensorInfo, sensorState, stateOf } from './glucose';

const limits = { target_min_mg_dl: 70, target_max_mg_dl: 180, critical_low_mg_dl: 55, critical_high_mg_dl: 250 };
const now = Date.parse('2026-12-29T12:00:00Z');
const ago = (minutes: number) => new Date(now - minutes * MINUTE).toISOString();

const reading = (value: number, minutes: number, source: GlucoseReading['source'] = 'cgm_sensor') =>
  ({ id: minutes, value_mg_dl: value, measured_at: ago(minutes), source, trend: 'stable' }) as GlucoseReading;
const prick = (value: number, minutes: number) => reading(value, minutes, 'manual_fingerstick');
const forecast = (over: Partial<GlucosePrediction> = {}) =>
  ({ predicted_mg_dl: 110, ci_low_mg_dl: 90, ci_high_mg_dl: 130, predicted_risk: 'none', horizon_minutes: 30, based_on_measured_at: ago(2), created_at: ago(2), ...over }) as GlucosePrediction;
const alert = (over: Partial<Alert>) =>
  ({ id: 'a', alert_type: 'critical_low', severity: 'critical', ack_status: 'pending', triggered_at: ago(1), ...over }) as Alert;
const sensor = (over: Partial<Device> = {}) =>
  ({ id: 's', device_type: 'cgm_sensor', connection_status: 'active', created_at: ago(9000), last_synced_at: ago(1), sensor_expires_at: null, ...over }) as Device;

describe('the band of a value', () => {
  it.each([
    [40, 'critical_low'], [55, 'critical_low'], [56, 'low'], [69, 'low'], [70, 'in_range'],
    [180, 'in_range'], [181, 'high'], [249, 'high'], [250, 'critical_high'],
  ])('%i mg/dL is %s', (value, state) => expect(classify(value, limits)).toBe(state));

  it('follows the limits of the person', () => {
    expect(classify(150, { ...limits, target_max_mg_dl: 140 })).toBe('high');
  });
});

describe('the state on the screen', () => {
  it('is never fine without a value, or with one older than 10 minutes', () => {
    expect(stateOf(null, limits, now)).toBe('stale');
    expect(stateOf(reading(110, 10), limits, now)).toBe('in_range');
    expect(stateOf(reading(110, 11), limits, now)).toBe('stale');
  });
});

describe('a dangerous finger-prick', () => {
  it('stays for an hour, whatever the sensor says after it', () => {
    expect(heldPrick([prick(62, 30), reading(95, 2)], limits, now)?.value_mg_dl).toBe(62);
    expect(heldPrick([prick(310, 59)], limits, now)?.value_mg_dl).toBe(310);
    expect(heldPrick([prick(62, 60)], limits, now)).toBeNull();
  });

  it('goes away with another finger-prick, and does not exist for a value that is only high', () => {
    expect(heldPrick([prick(62, 30), prick(98, 10)], limits, now)).toBeNull();
    expect(heldPrick([prick(200, 5)], limits, now)).toBeNull();
    expect(heldPrick([reading(50, 5)], limits, now)).toBeNull();
  });
});

describe('the forecast', () => {
  it('is shown for 15 minutes', () => {
    expect(currentForecast(forecast({ created_at: ago(14) }), null, limits, now)).not.toBeNull();
    expect(currentForecast(forecast({ created_at: ago(15) }), null, limits, now)).toBeNull();
  });

  it('is dropped when a finger-prick out of range comes after it', () => {
    expect(currentForecast(forecast(), prick(320, 1), limits, now)).toBeNull();
    expect(currentForecast(forecast(), prick(120, 1), limits, now)).not.toBeNull();
    expect(currentForecast(forecast(), prick(320, 5), limits, now)).not.toBeNull();
  });

  it('looks at the whole interval, and says nothing to someone who is low', () => {
    expect(forecastAdvice(forecast(), 'in_range', limits)).toBe('stays_in_range');
    expect(forecastAdvice(forecast({ ci_low_mg_dl: 65 }), 'in_range', limits)).toBe('may_drop');
    expect(forecastAdvice(forecast({ ci_low_mg_dl: 65 }), 'high', limits)).toBe('may_drop');
    expect(forecastAdvice(forecast({ ci_high_mg_dl: 190 }), 'in_range', limits)).toBe('may_rise');
    expect(forecastAdvice(forecast({ ci_high_mg_dl: 190 }), 'high', limits)).toBeNull();
    expect(forecastAdvice(forecast(), 'low', limits)).toBeNull();
  });
});

describe('the alert shown first', () => {
  it('is the most severe, then the newest, and never information', () => {
    const list = [
      alert({ id: 'info', severity: 'info', triggered_at: ago(0) }),
      alert({ id: 'warning', severity: 'warning', alert_type: 'predicted_high', triggered_at: ago(1) }),
      alert({ id: 'old', triggered_at: ago(20) }),
      alert({ id: 'new', triggered_at: ago(5) }),
      alert({ id: 'seen', ack_status: 'acknowledged', triggered_at: ago(0) }),
    ];
    expect(mostUrgent(list, now)?.id).toBe('new');
    expect(mostUrgent([list[0]!], now)).toBeNull();
  });

  it('leaves a predicted low to the history after half an hour', () => {
    expect(mostUrgent([alert({ alert_type: 'predicted_low', triggered_at: ago(29) })], now)).not.toBeNull();
    expect(mostUrgent([alert({ alert_type: 'predicted_low', triggered_at: ago(30) })], now)).toBeNull();
  });
});

describe('the sensor', () => {
  it('is connected only with a recent value', () => {
    expect(sensorState(null, null, now)).toBe('none');
    expect(sensorState(sensor(), ago(3), now)).toBe('connected');
    expect(sensorState(sensor(), ago(40), now)).toBe('lost');
    expect(sensorState(sensor({ last_synced_at: null }), null, now)).toBe('waiting');
    expect(sensorState(sensor({ connection_status: 'warming_up' }), ago(1), now)).toBe('warming_up');
    expect(sensorState(sensor({ sensor_expires_at: ago(5) }), ago(40), now)).toBe('ended');
    expect(sensorState(sensor({ connection_status: 'expired' }), ago(1), now)).toBe('ended');
  });

  it('of a Dexcom account is never lost: its values are always late', () => {
    const account = { connected_account: 'dexcom', last_synced_at: ago(2) } as const;
    expect(sensorState(sensor(account), ago(190), now)).toBe('delayed');
    expect(sensorState(sensor(account), null, now)).toBe('delayed');
    expect(sensorState(sensor({ ...account, connection_status: 'disconnected' }), ago(600), now)).toBe('signed_out');
    // When it was asked is not when a value was measured.
    expect(sensorInfo([sensor(account)], null, now).last).toBeNull();
  });

  it('is the one in use, not the one it replaced', () => {
    const [ended, replaced] = [sensor({ id: 'ended', connection_status: 'expired', created_at: ago(5) }), sensor({ connection_status: 'replaced', created_at: ago(5) })];
    expect(currentSensor([ended, replaced, sensor({ id: 'new', created_at: ago(9) })])?.id).toBe('new');
    expect(currentSensor([ended, replaced])?.id).toBe('ended');
    expect(currentSensor([replaced])).toBeNull();
    expect(currentSensor([sensor({ device_type: 'smartwatch' })])).toBeNull();
  });
});
