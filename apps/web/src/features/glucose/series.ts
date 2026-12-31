// From what the API gives to what the charts draw. Nothing here draws.
import type { GlucoseReading, GlucoseSeries } from '../../api/types';
import { clockOf, DAY, dayOf, HOUR, MINUTE, startOf } from '../../lib/dates';

/** One place on the line. `band` is the lowest and the highest of an hour or a day. A `null` value is a hole. */
export type Point = { at: number; value: number | null; band?: [low: number, high: number] };

/** What one point stands for: a reading, or the mean of 15 minutes, an hour or a day. */
export type Each = 'reading' | 'quarter' | 'hour' | 'day';
export type Line = { each: Each; points: Point[] };

/** A line never crosses a time without readings: that would be inventing them. */
function withHoles(points: Point[], longest: number): Point[] {
  return points.flatMap((p, i) => {
    const before = points[i - 1];
    return before && p.at - before.at > longest ? [{ at: before.at + 1, value: null }, p] : [p];
  });
}

export function fromReadings(readings: GlucoseReading[]): Line {
  const points = readings.map((r) => ({ at: Date.parse(r.measured_at), value: r.value_mg_dl }));
  return { each: 'reading', points: withHoles(points.toSorted((a, b) => a.at - b.at), 20 * MINUTE) };
}

function fromSeries({ items, resolution }: GlucoseSeries): Line {
  const size = resolution === '1h' ? HOUR : 15 * MINUTE;
  // Drawn in the middle of its hour, not at the start of it.
  const points = items.map((p): Point => ({ at: Date.parse(p.bucket_start) + size / 2, value: p.mean_mg_dl, band: [p.min_mg_dl, p.max_mg_dl] }));
  return { each: resolution === '1h' ? 'hour' : 'quarter', points: withHoles(points, 2 * size) };
}

/** One point for each day: the mean of the day, and its lowest and highest. */
function fromSeriesByDay({ items }: GlucoseSeries): Line {
  const days = Map.groupBy(items, (p) => dayOf(p.bucket_start));
  const points = [...days].map(([day, hours]): Point => {
    const readings = hours.reduce((sum, h) => sum + h.readings_count, 0);
    const mean = hours.reduce((sum, h) => sum + h.mean_mg_dl * h.readings_count, 0) / readings;
    const band: Point['band'] = [Math.min(...hours.map((h) => h.min_mg_dl)), Math.max(...hours.map((h) => h.max_mg_dl))];
    return { at: startOf(day).getTime() + DAY / 2, value: Math.round(mean), band };
  });
  return { each: 'day', points: withHoles(points, 1.5 * DAY) };
}

/** The means that the API gives, joined by day in more than a week: more points than that are only noise. */
export const lineOf = (series: GlucoseSeries, days: number): Line => (days > 7 ? fromSeriesByDay(series) : fromSeries(series));

/** The lowest and the highest value of a line. `null` when there are none. */
export function extremes(points: Point[]): { low: number; high: number } | null {
  const values = points.flatMap((p) => p.band ?? (p.value === null ? [] : [p.value]));
  return values.length ? { low: Math.min(...values), high: Math.max(...values) } : null;
}

/** One hour of the day, over several days: half of the values are between p25 and p75, and 8 in 10 between p10 and p90. */
export type TypicalHour = { hour: number; p10: number; p25: number; median: number; p75: number; p90: number };

/** The days that a typical day needs, as in the Android app. */
const TYPICAL_DAYS = 5;

/**
 * How the days of a period usually go, hour by hour: what doctors call the ambulatory
 * glucose profile (AGP). `null` with too few days, or when an hour never has readings.
 */
export function typicalDay({ items }: GlucoseSeries): TypicalHour[] | null {
  const days = new Set(items.map((p) => dayOf(p.bucket_start)));
  const hours = Map.groupBy(items, (p) => Number(clockOf(p.bucket_start).slice(0, 2)));
  if (days.size < TYPICAL_DAYS || hours.size < 24) return null;
  return [...hours]
    .map(([hour, points]) => {
      const values = points.map((p) => p.mean_mg_dl).toSorted((a, b) => a - b);
      const at = (share: number) => values[Math.round((values.length - 1) * share)]!;
      return { hour, p10: at(0.1), p25: at(0.25), median: at(0.5), p75: at(0.75), p90: at(0.9) };
    })
    .toSorted((a, b) => a.hour - b.hour);
}
