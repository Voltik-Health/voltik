import type { ClinicalReport } from '../../api/types';
import { num } from '../../lib/numbers';
import { useCopy, useLocale } from '../i18n/useLocale';
import './glucose.css';

const pt = {
  very_high: 'Muito alto, mais de 250',
  high: 'Alto, 181 a 250',
  all_high: 'Alto, mais de 180',
  in_range: 'No intervalo, 70 a 180',
  low: 'Baixo, 54 a 69',
  all_low: 'Baixo, menos de 70',
  very_low: 'Muito baixo, menos de 54',
  unit: 'Valores em mg/dL. São os limites usados em todo o mundo para comparar dias e pessoas.',
};
const en: typeof pt = {
  very_high: 'Very high, over 250',
  high: 'High, 181 to 250',
  all_high: 'High, over 180',
  in_range: 'In range, 70 to 180',
  low: 'Low, 54 to 69',
  all_low: 'Low, under 70',
  very_low: 'Very low, under 54',
  unit: 'Values in mg/dL. These are the limits used all over the world to compare days and people.',
};

type Nullable<T> = { [K in keyof T]: T[K] | null };
/** The same five figures in the statistics of a period and in a report. */
export type Shares = Nullable<
  Pick<ClinicalReport, 'time_in_range_percent' | 'time_below_range_percent' | 'time_below_54_percent' | 'time_above_range_percent' | 'time_above_250_percent'>
>;

/** From the highest to the lowest. Old reports do not have the two extremes apart. */
function bandsOf(shares: Shares) {
  const { time_above_range_percent: above, time_above_250_percent: over250, time_in_range_percent: inside } = shares;
  const { time_below_range_percent: below, time_below_54_percent: under54 } = shares;
  const rest = (all: number | null, part: number | null) => Math.max(0, (all ?? 0) - (part ?? 0));
  return [
    ...(over250 === null ? [] : [{ band: 'very_high', name: 'very_high', percent: over250 } as const]),
    { band: 'high', name: over250 === null ? 'all_high' : 'high', percent: rest(above, over250) } as const,
    { band: 'in_range', name: 'in_range', percent: inside ?? 0 } as const,
    { band: 'low', name: under54 === null ? 'all_low' : 'low', percent: rest(below, under54) } as const,
    ...(under54 === null ? [] : [{ band: 'very_low', name: 'very_low', percent: under54 } as const]),
  ];
}

/** How much of the time was spent in each range. The list says everything the bar shows. */
export function RangeBar({ shares }: { shares: Shares }) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const bands = bandsOf(shares);
  return (
    <div className="ranges">
      <Bar bands={bands.toReversed()} />
      <ul>
        {bands.map((b) => (
          <li key={b.band}>
            <span className="ranges__key" data-band={b.band} aria-hidden />
            {t[b.name]}
            <b>{num(b.percent, locale)}%</b>
          </li>
        ))}
      </ul>
      <p className="muted">{t.unit}</p>
    </div>
  );
}

function Bar({ bands }: { bands: { band: string; percent: number }[] }) {
  return (
    <div className="ranges__bar" aria-hidden>
      {bands
        .filter((b) => b.percent > 0)
        .map((b) => (
          <span key={b.band} data-band={b.band} style={{ flex: `${b.percent} 1 0` }} />
        ))}
    </div>
  );
}

/** Only the bar, for a line of a list: the figures are written beside it. */
export function RangeStrip({ inside, below }: { inside: number; below: number }) {
  const above = Math.max(0, 100 - inside - below);
  return (
    <div className="ranges ranges--strip">
      <Bar
        bands={[
          { band: 'low', percent: below },
          { band: 'in_range', percent: inside },
          { band: 'high', percent: above },
        ]}
      />
    </div>
  );
}
