import { useState } from 'react';
import { Area, CartesianGrid, ComposedChart, Line, ReferenceArea, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis, type TooltipContentProps } from 'recharts';

import type { GlucoseLimits, GlucosePrediction } from '../../api/types';
import { addDays, DAY, dayOf, HOUR, shortDayText, startOf, timeText, weekdayText, whenText } from '../../lib/dates';
import { classify, forecastTime } from '../../lib/glucose';
import { useCopy, useLocale } from '../i18n/useLocale';
import { extremes, type Each, type Line as Values, type Point } from './series';
import { glucoseTexts } from './texts';
import './glucose.css';

const pt = {
  summary: (low: number, high: number) => (low === high ? `Um só valor: ${low} mg/dL.` : `Entre ${low} e ${high} mg/dL.`),
  each: { quarter: 'de 15 minutos', hour: 'de uma hora', day: 'de um dia' } as Record<Each, string>,
  average: (what: string) => `Cada ponto é a média ${what}, e a mancha vai do valor mais baixo ao mais alto.`,
  none: 'Sem leituras neste período.',
  table: 'Ver os valores numa tabela',
  when: 'Quando',
  value: 'Glicemia (mg/dL)',
  lowest: 'Mais baixo',
  highest: 'Mais alto',
  between: (low: number, high: number) => `de ${low} a ${high}`,
  forecast: 'Previsão experimental',
  mean: 'média',
};
const en: typeof pt = {
  summary: (low, high) => (low === high ? `A single value: ${low} mg/dL.` : `Between ${low} and ${high} mg/dL.`),
  each: { quarter: '15 minutes', hour: 'an hour', day: 'a day' } as Record<Each, string>,
  average: (what) => `Each point is the average of ${what}, and the shade goes from the lowest to the highest value.`,
  none: 'No readings in this period.',
  table: 'See the values in a table',
  when: 'When',
  value: 'Glucose (mg/dL)',
  lowest: 'Lowest',
  highest: 'Highest',
  between: (low, high) => `${low} to ${high}`,
  forecast: 'Experimental forecast',
  mean: 'average',
};

type Row = Point & { forecast?: number; forecastBand?: [number, number] };

type Props = {
  /** What it shows, read out before the values: 'Últimas 3 horas'. */
  title: string;
  line: Values;
  limits: GlucoseLimits;
  /** The two ends of the time axis. */
  from: number;
  to: number;
  forecast?: GlucosePrediction | null;
  height?: number;
  /** New values are on their way: the old ones stay, fainter. */
  updating?: boolean;
};

/**
 * The glucose over time, with the person's own range behind it. The same values are
 * in the sentence above and in the table below, for whoever does not see the lines.
 */
export function GlucoseChart({ title, line, limits, from, to, forecast, height = 260, updating = false }: Props) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const { points, each } = line;
  const range = extremes(points);
  const averages = each !== 'reading';
  const long = to - from > 1.5 * DAY;

  const rows: Row[] = [...points];
  const last = points.findLast((p) => p.value !== null);
  if (forecast && last) {
    // The dashed line leaves from the last value, so the two lines touch.
    rows[rows.lastIndexOf(last)] = { ...last, forecast: last.value!, forecastBand: [last.value!, last.value!] };
    rows.push({ at: forecastTime(forecast), value: null, forecast: forecast.predicted_mg_dl, forecastBand: [forecast.ci_low_mg_dl, forecast.ci_high_mg_dl] });
  }

  const top = Math.max(limits.critical_high_mg_dl, Math.ceil(((range?.high ?? 0) + 10) / 50) * 50);
  const bottom = Math.min(40, range?.low ?? 40);
  const axis = { stroke: 'var(--v-border-strong)', tick: { fill: 'var(--v-text-muted)', fontSize: 14 }, tickLine: false, axisLine: false };

  return (
    <figure className={`chart ${updating ? 'chart--updating' : ''}`.trim()}>
      <figcaption>
        <span className="sr-only">{title}. </span>
        {range ? t.summary(range.low, range.high) : t.none} {range && averages && t.average(t.each[each])}
      </figcaption>
      {range && (
        <>
          <ResponsiveContainer width="100%" height={height} initialDimension={{ width: 600, height }}>
            <ComposedChart data={rows} margin={{ top: 8, right: 8, bottom: 0, left: 0 }} title={title}>
              <ReferenceArea y1={limits.target_min_mg_dl} y2={limits.target_max_mg_dl} fill="var(--v-chart-target-band-fill)" fillOpacity={1} />
              <CartesianGrid vertical={false} stroke="var(--v-chart-grid-line)" />
              <XAxis
                {...axis}
                dataKey="at"
                type="number"
                domain={[from, to]}
                ticks={ticksOf(from, to)}
                minTickGap={14}
                tickFormatter={(at: number) => (!long ? timeText(at) : to - from > 8 * DAY ? shortDayText(dayOf(at), locale) : weekdayText(dayOf(at), locale))}
              />
              <YAxis {...axis} width={42} domain={[bottom, top]} ticks={[limits.target_min_mg_dl, limits.target_max_mg_dl, top]} />
              {[limits.target_min_mg_dl, limits.target_max_mg_dl].map((y) => (
                <ReferenceLine key={y} y={y} stroke="var(--v-chart-target-band-stroke)" strokeWidth={1.5} strokeDasharray="4 4" />
              ))}
              <Area dataKey="band" stroke="none" fill="var(--v-chart-glucose-line)" fillOpacity={0.12} isAnimationActive={false} activeDot={false} />
              <Area dataKey="forecastBand" stroke="none" fill="var(--v-chart-prediction-line)" fillOpacity={0.14} isAnimationActive={false} activeDot={false} />
              <Line dataKey="value" type="monotone" stroke="var(--v-chart-glucose-line)" strokeWidth={2.5} dot={false} isAnimationActive={false} />
              <Line dataKey="forecast" stroke="var(--v-chart-prediction-line)" strokeWidth={2.5} strokeDasharray="3 6" strokeLinecap="round" dot={false} isAnimationActive={false} />
              <Tooltip cursor={{ stroke: 'var(--v-border-strong)' }} isAnimationActive={false} content={(props) => <Readout {...props} limits={limits} />} />
            </ComposedChart>
          </ResponsiveContainer>
          <Table caption={title} points={points} averages={averages} />
        </>
      )}
    </figure>
  );
}

/** Where the time axis has a number: midnights in a long period, round hours in a short one. */
function ticksOf(from: number, to: number): number[] {
  const span = to - from;
  if (span > 1.5 * DAY) {
    const days: number[] = [];
    const step = Math.max(1, Math.round(span / DAY / 7));
    for (let day = dayOf(from); startOf(day).getTime() < to; day = addDays(day, step)) days.push(startOf(day).getTime() + DAY / 2);
    return days;
  }
  const step = span > 12 * HOUR ? 3 * HOUR : span > 5 * HOUR ? HOUR : HOUR / 2;
  const first = startOf(dayOf(from)).getTime();
  const hours: number[] = [];
  for (let at = first + Math.ceil((from - first) / step) * step; at <= to; at += step) hours.push(at);
  return hours;
}

/** What is under the pointer, or under the arrow keys. */
function Readout({ active, payload, limits }: TooltipContentProps & { limits: GlucoseLimits }) {
  const t = useCopy({ pt, en });
  const states = useCopy(glucoseTexts).states;
  const locale = useLocale();
  const row = payload[0]?.payload as Row | undefined;
  if (!active || !row) return null;
  const value = row.value ?? row.forecast;
  if (value === undefined) return null;
  return (
    <div className="readout">
      <strong>{value} mg/dL</strong>
      <span>{row.value === null ? t.forecast : states[classify(value, limits)]}</span>
      {row.band && <span>{t.between(...row.band)}</span>}
      {row.value === null && row.forecastBand && <span>{t.between(...row.forecastBand)}</span>}
      <small>{whenText(row.at, locale)}</small>
    </div>
  );
}

function Table({ caption, points, averages }: { caption: string; points: Point[]; averages: boolean }) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  // A day has almost 300 readings: they are only written when someone opens the table.
  const [open, setOpen] = useState(false);
  return (
    <details className="chart__table" onToggle={(event) => setOpen(event.currentTarget.open)}>
      <summary>{t.table}</summary>
      {open && (
        // What scrolls has to be reached with the keyboard too.
        // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex
        <div className="scroll" role="region" aria-label={caption} tabIndex={0}>
          <table>
            <caption className="sr-only">{caption}</caption>
            <thead>
              <tr>
                <th scope="col">{t.when}</th>
                <th scope="col">
                  {t.value}
                  {averages && `, ${t.mean}`}
                </th>
                {averages && <th scope="col">{t.lowest}</th>}
                {averages && <th scope="col">{t.highest}</th>}
              </tr>
            </thead>
            <tbody>
              {points
                .filter((p) => p.value !== null)
                .toReversed()
                .map((p) => (
                  <tr key={p.at}>
                    <th scope="row">{whenText(p.at, locale)}</th>
                    <td>{p.value}</td>
                    {averages && <td>{p.band?.[0]}</td>}
                    {averages && <td>{p.band?.[1]}</td>}
                  </tr>
                ))}
            </tbody>
          </table>
        </div>
      )}
    </details>
  );
}
