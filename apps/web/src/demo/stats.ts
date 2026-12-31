// The metrics of the consensus on time in range, worked out as the backend does
// (backend/internal/domain/stats.go), but with a reading every 5 minutes.
import type { ClinicalReport, GlucoseLimits, GlucoseSeries, GlucoseStats, ReportCreate } from '../api/types';
import { DAY, daysToInstants, HOUR, MINUTE } from '../lib/dates';
import { idOf } from './random';
import { STEP, type Point } from './simulator';

const round = (value: number, digits = 1) => Math.round(value * 10 ** digits) / 10 ** digits;

/** Times out of the range for 15 minutes or more. It ends after 15 minutes back in it. */
function episodes(points: Point[], out: (value: number) => boolean): number {
  let count = 0, outRun = 0, inRun = 0, inside = false;
  points.forEach((p, i) => {
    if (i > 0 && p.at - points[i - 1]!.at > 15 * MINUTE) { outRun = 0; inRun = 0; inside = false; }
    if (out(p.value)) { outRun += STEP; inRun = 0; } else { inRun += STEP; outRun = 0; }
    if (!inside && outRun >= 15 * MINUTE) { inside = true; count += 1; }
    if (inside && inRun >= 15 * MINUTE) inside = false;
  });
  return count;
}

export function statsOf(points: Point[], from: number, to: number, limits: GlucoseLimits, active_minutes: number, now = Date.now()): GlucoseStats {
  const values = points.map((p) => p.value);
  const n = values.length;
  const share = (test: (v: number) => boolean) => (n ? round((100 * values.filter(test).length) / n) : null);
  const mean = n ? values.reduce((a, b) => a + b, 0) / n : null;
  const sd = mean === null ? null : Math.sqrt(values.reduce((a, v) => a + (v - mean) ** 2, 0) / n);
  const coverage = round(Math.min(100, (100 * n) / Math.max(1, Math.ceil((Math.min(to, now) - from) / STEP))));
  const below = share((v) => v < 70);
  const above = share((v) => v > 180);
  return {
    from: new Date(from).toISOString(), to: new Date(to).toISOString(), target_min_mg_dl: limits.target_min_mg_dl, target_max_mg_dl: limits.target_max_mg_dl,
    readings_count: n, coverage_percent: coverage,
    // The three shares always add up to 100.
    time_in_range_percent: below === null || above === null ? null : round(100 - below - above), time_below_range_percent: below, time_below_54_percent: share((v) => v < 54),
    time_above_range_percent: above, time_above_250_percent: share((v) => v > 250),
    time_in_target_percent: share((v) => v >= limits.target_min_mg_dl && v <= limits.target_max_mg_dl),
    mean_glucose_mg_dl: mean === null ? null : Math.round(mean), std_dev_mg_dl: sd === null ? null : round(sd),
    coefficient_of_variation_percent: mean === null || sd === null ? null : round((100 * sd) / mean),
    gmi_percent: mean !== null && to - from >= 14 * DAY - HOUR && coverage >= 70 ? round(3.31 + 0.02392 * mean, 2) : null,
    hypo_episodes: episodes(points, (v) => v < 70), hyper_episodes: episodes(points, (v) => v > 180), active_minutes,
  };
}

/** Mean, minimum and maximum of each 15 minutes or hour. Hours without readings are left out. */
export function seriesOf(points: Point[], from: number, resolution: GlucoseSeries['resolution']): GlucoseSeries {
  const size = resolution === '1h' ? HOUR : 15 * MINUTE;
  const buckets = new Map<number, number[]>();
  for (const { at, value } of points) {
    const start = from + Math.floor((at - from) / size) * size;
    buckets.set(start, [...(buckets.get(start) ?? []), value]);
  }
  return {
    resolution,
    items: [...buckets].map(([start, values]) => ({
      bucket_start: new Date(start).toISOString(), mean_mg_dl: Math.round(values.reduce((a, b) => a + b, 0) / values.length),
      min_mg_dl: Math.min(...values), max_mg_dl: Math.max(...values), readings_count: values.length,
    })),
  };
}

/** A report: the metrics of whole days, kept as they were when it was made. */
export function reportOf(
  patientId: string, { period_type, start_date, end_date }: ReportCreate, by: ClinicalReport['generated_by_role'], stats: GlucoseStats, created_at: string, iris_summary: string | null,
): ClinicalReport {
  const {
    target_min_mg_dl, target_max_mg_dl, coverage_percent, time_below_54_percent, time_above_250_percent, time_in_target_percent,
    std_dev_mg_dl, coefficient_of_variation_percent, gmi_percent, hypo_episodes, hyper_episodes,
  } = stats;
  return {
    id: idOf(`report ${patientId} ${start_date} ${end_date} ${created_at}`), period_type, start_date, end_date, generated_by_role: by,
    target_min_mg_dl, target_max_mg_dl, coverage_percent, time_below_54_percent, time_above_250_percent, time_in_target_percent,
    std_dev_mg_dl, coefficient_of_variation_percent, gmi_percent, hypo_episodes, hyper_episodes,
    low_coverage: coverage_percent < 70, time_in_range_percent: stats.time_in_range_percent ?? 0, time_below_range_percent: stats.time_below_range_percent ?? 0,
    time_above_range_percent: stats.time_above_range_percent ?? 0, mean_glucose_mg_dl: stats.mean_glucose_mg_dl ?? 0, iris_summary,
    work_impact_analysis: stats.active_minutes > 300 ? `Foram ${Math.round(stats.active_minutes / 60)} horas de atividade neste período. As descidas aconteceram sobretudo nas horas a seguir ao esforço.` : null,
    created_at,
  };
}

/** What Iris would write about a report, in plain Portuguese. */
export function summaryOf(r: Pick<ClinicalReport, 'time_in_range_percent' | 'hypo_episodes' | 'hyper_episodes' | 'mean_glucose_mg_dl'>): string {
  const often = (n: number, one: string, many: string) => (n === 0 ? `Não teve ${many}.` : n === 1 ? `Teve um ${one}.` : `Teve ${n} ${many}.`);
  return [
    `Nestes dias esteve ${Math.round(r.time_in_range_percent)}% do tempo dentro do intervalo, com uma média de ${r.mean_glucose_mg_dl} mg/dL.`,
    often(r.hypo_episodes, 'momento com valores baixos', 'momentos com valores baixos'),
    often(r.hyper_episodes, 'momento com valores altos', 'momentos com valores altos'),
    'Leve estes números à próxima consulta e fale deles com o seu médico.',
  ].join(' ');
}

export const instantsOf = (from: string, to: string) => {
  const range = daysToInstants(from, to);
  return [Date.parse(range.from), Date.parse(range.to)] as const;
};
