// From what the API gives to what the charts draw. Nothing here draws.
import type { GlucoseReading, GlucoseSeries, GlucoseSeriesPoint } from '../../api/types';
import { DAY, dayOf, HOUR, MINUTE, startOf } from '../../lib/dates';

/** One place on the line. `band` is the lowest and the highest of an hour or a day. A `null` value is a hole. */
export type Point = { at: number; value: number | null; band?: [low: number, high: number] };

/** A line never crosses a time without readings: that would be inventing them. */
function withHoles(points: Point[], longest: number): Point[] {
  return points.flatMap((p, i) => {
    const before = points[i - 1];
    return before && p.at - before.at > longest ? [{ at: before.at + 1, value: null }, p] : [p];
  });
}

export function fromReadings(readings: GlucoseReading[]): Point[] {
  const points = readings.map((r) => ({ at: Date.parse(r.measured_at), value: r.value_mg_dl }));
  return withHoles(points.toSorted((a, b) => a.at - b.at), 20 * MINUTE);
}

export function fromSeries(points: GlucoseSeriesPoint[], resolution: GlucoseSeries['resolution']): Point[] {
  const size = resolution === '1h' ? HOUR : 15 * MINUTE;
  return withHoles(
    // Drawn in the middle of its hour, not at the start of it.
    points.map((p) => ({ at: Date.parse(p.bucket_start) + size / 2, value: p.mean_mg_dl, band: [p.min_mg_dl, p.max_mg_dl] })),
    2 * size,
  );
}

/** One point for each day, for a long period: the mean of the day, and its lowest and highest. */
export function fromSeriesByDay(points: GlucoseSeriesPoint[]): Point[] {
  const days = Map.groupBy(points, (p) => dayOf(p.bucket_start));
  return withHoles(
    [...days].map(([day, hours]) => {
      const readings = hours.reduce((sum, h) => sum + h.readings_count, 0);
      const mean = hours.reduce((sum, h) => sum + h.mean_mg_dl * h.readings_count, 0) / readings;
      const band: Point['band'] = [Math.min(...hours.map((h) => h.min_mg_dl)), Math.max(...hours.map((h) => h.max_mg_dl))];
      return { at: startOf(day).getTime() + DAY / 2, value: Math.round(mean), band };
    }),
    1.5 * DAY,
  );
}

/** The lowest and the highest value of a line. `null` when there are none. */
export function extremes(points: Point[]): { low: number; high: number } | null {
  const values = points.flatMap((p) => p.band ?? (p.value === null ? [] : [p.value]));
  return values.length ? { low: Math.min(...values), high: Math.max(...values) } : null;
}
