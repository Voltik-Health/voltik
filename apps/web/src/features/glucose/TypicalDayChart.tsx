import { Area, ComposedChart, Line, ResponsiveContainer, Tooltip, XAxis, YAxis, type TooltipContentProps } from 'recharts';

import type { GlucoseLimits } from '../../api/types';
import { useCopy } from '../i18n/useLocale';
import { axis, valueAxis } from './axes';
import { ChartTable } from './ChartTable';
import type { TypicalHour } from './series';
import { TargetBand } from './TargetBand';
import './glucose.css';

const pt = {
  hour: (h: number) => `${h} h`,
  summary: (low: number, lowAt: string, high: number, highAt: string) => `O mais baixo costuma ser às ${lowAt}, cerca de ${low} mg/dL, e o mais alto às ${highAt}, cerca de ${high} mg/dL.`,
  median: 'Mediana dos dias',
  middle: 'Metade dos dias (percentis 25 a 75)',
  most: '8 em cada 10 dias (percentis 10 a 90)',
  between: (low: number, high: number) => `de ${low} a ${high}`,
  when: 'Hora',
  columns: ['Percentil 10', 'Percentil 25', 'Mediana (mg/dL)', 'Percentil 75', 'Percentil 90'],
};
const en: typeof pt = {
  hour: (h) => `${String(h).padStart(2, '0')}:00`,
  summary: (low, lowAt, high, highAt) => `It is usually lowest at ${lowAt}, about ${low} mg/dL, and highest at ${highAt}, about ${high} mg/dL.`,
  median: 'Median of the days',
  middle: 'Half of the days (percentiles 25 to 75)',
  most: '8 in 10 days (percentiles 10 to 90)',
  between: (low, high) => `${low} to ${high}`,
  when: 'Hour',
  columns: ['Percentile 10', 'Percentile 25', 'Median (mg/dL)', 'Percentile 75', 'Percentile 90'],
};

type Row = { at: number; hour: number; median: number; middle: [number, number]; most: [number, number] };
type Props = { title: string; hours: TypicalHour[]; limits: GlucoseLimits; updating?: boolean };

/** From midnight to midnight, how the days of a period usually go (typicalDay in series.ts). */
export function TypicalDayChart({ title, hours, limits, updating = false }: Props) {
  const t = useCopy({ pt, en });
  const byMedian = hours.toSorted((a, b) => a.median - b.median);
  const lowest = byMedian[0]!;
  const highest = byMedian.at(-1)!;
  // Each hour is drawn in its middle.
  const rows: Row[] = hours.map((h) => ({ at: h.hour + 0.5, hour: h.hour, median: h.median, middle: [h.p25, h.p75], most: [h.p10, h.p90] }));
  return (
    <figure className={`chart ${updating ? 'chart--updating' : ''}`.trim()}>
      <figcaption>
        <span className="sr-only">{title}. </span>
        {t.summary(lowest.median, t.hour(lowest.hour), highest.median, t.hour(highest.hour))}
      </figcaption>
      <ResponsiveContainer width="100%" height={260} initialDimension={{ width: 600, height: 260 }}>
        <ComposedChart data={rows} margin={{ top: 8, right: 8, bottom: 0, left: 0 }} title={title}>
          <TargetBand limits={limits} />
          <XAxis {...axis} dataKey="at" type="number" domain={[0, 24]} ticks={[0, 6, 12, 18, 24]} tickFormatter={(at: number) => t.hour(at)} />
          <YAxis {...valueAxis(limits, Math.min(...hours.map((h) => h.p10)), Math.max(...hours.map((h) => h.p90)))} />
          <Area dataKey="most" type="monotone" stroke="none" fill="var(--v-chart-glucose-line)" fillOpacity={0.12} isAnimationActive={false} activeDot={false} />
          <Area dataKey="middle" type="monotone" stroke="none" fill="var(--v-chart-glucose-line)" fillOpacity={0.24} isAnimationActive={false} activeDot={false} />
          <Line dataKey="median" type="monotone" stroke="var(--v-chart-glucose-line)" strokeWidth={2.5} dot={false} isAnimationActive={false} />
          <Tooltip cursor={{ stroke: 'var(--v-border-strong)' }} isAnimationActive={false} content={(props) => <Readout {...props} />} />
        </ComposedChart>
      </ResponsiveContainer>
      <ul className="legend">
        <li data-mark="line">{t.median}</li>
        <li data-mark="middle">{t.middle}</li>
        <li data-mark="most">{t.most}</li>
      </ul>
      <ChartTable caption={title} head={[t.when, ...t.columns]} rows={() => hours.map((h) => [t.hour(h.hour), h.p10, h.p25, h.median, h.p75, h.p90])} />
    </figure>
  );
}

function Readout({ active, payload }: TooltipContentProps) {
  const t = useCopy({ pt, en });
  const row = payload[0]?.payload as Row | undefined;
  if (!active || !row) return null;
  return (
    <div className="readout">
      <strong>{row.median} mg/dL</strong>
      <span>{t.between(...row.middle)}</span>
      <small>{t.hour(row.hour)}</small>
    </div>
  );
}
