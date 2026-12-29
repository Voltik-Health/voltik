import { expect, test } from 'vitest';

import type { GlucoseReading } from '../../api/types';
import { extremes, fromReadings, fromSeries, fromSeriesByDay } from './series';

const reading = (measured_at: string, value_mg_dl: number) => ({ measured_at, value_mg_dl }) as GlucoseReading;
const hour = (bucket_start: string, mean_mg_dl: number, min_mg_dl: number, max_mg_dl: number, readings_count = 12) => ({ bucket_start, mean_mg_dl, min_mg_dl, max_mg_dl, readings_count });

test('the line has a hole where there were no readings', () => {
  const points = fromReadings([reading('2026-12-29T11:00:00Z', 120), reading('2026-12-29T10:00:00Z', 100), reading('2026-12-29T10:05:00Z', 104)]);
  expect(points.map((p) => p.value)).toEqual([100, 104, null, 120]);
});

test('an hour is drawn in its middle, with its lowest and highest', () => {
  const [first] = fromSeries([hour('2026-12-29T10:00:00Z', 110, 90, 140)], '1h');
  expect(first).toEqual({ at: Date.parse('2026-12-29T10:30:00Z'), value: 110, band: [90, 140] });
});

test('a day weighs each hour by its readings', () => {
  const days = fromSeriesByDay([hour('2026-12-28T10:00:00Z', 100, 80, 120, 12), hour('2026-12-28T11:00:00Z', 200, 150, 260, 4), hour('2026-12-29T10:00:00Z', 90, 60, 95)]);
  expect(days.map((d) => d.value)).toEqual([125, 90]);
  expect(days[0]!.band).toEqual([80, 260]);
});

test('the extremes look at the bands, not only at the averages', () => {
  expect(extremes(fromSeries([hour('2026-12-29T10:00:00Z', 110, 61, 240)], '1h'))).toEqual({ low: 61, high: 240 });
  expect(extremes([])).toBeNull();
});
