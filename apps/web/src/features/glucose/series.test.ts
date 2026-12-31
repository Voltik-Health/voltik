import { expect, test } from 'vitest';

import type { GlucoseReading, GlucoseSeriesPoint } from '../../api/types';
import { extremes, fromReadings, lineOf, typicalDay } from './series';

const reading = (measured_at: string, value_mg_dl: number) => ({ measured_at, value_mg_dl }) as GlucoseReading;
const hour = (bucket_start: string, mean_mg_dl: number, min_mg_dl: number, max_mg_dl: number, readings_count = 12): GlucoseSeriesPoint => ({ bucket_start, mean_mg_dl, min_mg_dl, max_mg_dl, readings_count });
const hours = (...items: GlucoseSeriesPoint[]) => ({ resolution: '1h' as const, items });

test('the line has a hole where there were no readings', () => {
  const { points } = fromReadings([reading('2026-12-29T11:00:00Z', 120), reading('2026-12-29T10:00:00Z', 100), reading('2026-12-29T10:05:00Z', 104)]);
  expect(points.map((p) => p.value)).toEqual([100, 104, null, 120]);
});

test('an hour is drawn in its middle, with its lowest and highest', () => {
  const line = lineOf(hours(hour('2026-12-29T10:00:00Z', 110, 90, 140)), 7);
  expect(line).toEqual({ each: 'hour', points: [{ at: Date.parse('2026-12-29T10:30:00Z'), value: 110, band: [90, 140] }] });
});

test('in more than a week there is one point for each day, which weighs each hour by its readings', () => {
  const { each, points } = lineOf(hours(hour('2026-12-28T10:00:00Z', 100, 80, 120, 12), hour('2026-12-28T11:00:00Z', 200, 150, 260, 4), hour('2026-12-29T10:00:00Z', 90, 60, 95)), 30);
  expect(each).toBe('day');
  expect(points.map((p) => p.value)).toEqual([125, 90]);
  expect(points[0]!.band).toEqual([80, 260]);
});

test('the extremes look at the bands, not only at the averages', () => {
  expect(extremes(lineOf(hours(hour('2026-12-29T10:00:00Z', 110, 61, 240)), 1).points)).toEqual({ low: 61, high: 240 });
  expect(extremes([])).toBeNull();
});

test('a typical day has the percentiles of each hour, and needs 5 days with every hour', () => {
  // Five days in Portugal: at 10 h the values are 100, 110, 120, 130 and 200, and 90 at any other hour.
  const at10 = [100, 110, 120, 130, 200];
  const days = at10.flatMap((value, d) => Array.from({ length: 24 }, (_, h) => hour(`2026-12-${20 + d}T${String(h).padStart(2, '0')}:00:00Z`, h === 10 ? value : 90, 80, 210)));
  const day = typicalDay(hours(...days))!;
  expect(day).toHaveLength(24);
  expect(day[10]).toEqual({ hour: 10, p10: 100, p25: 110, median: 120, p75: 130, p90: 200 });
  expect(day[0]).toEqual({ hour: 0, p10: 90, p25: 90, median: 90, p75: 90, p90: 90 });
  expect(typicalDay(hours(...days.slice(0, 4 * 24)))).toBeNull();
  expect(typicalDay(hours(...days.filter((p) => !p.bucket_start.includes('T03'))))).toBeNull();
});
