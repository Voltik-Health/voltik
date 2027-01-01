import { lazy, Suspense, useState } from 'react';
import { Link } from 'react-router';

import type { GlucoseLimits, GlucosePrediction } from '../../api/types';
import { Segmented } from '../../components/ui/Segmented';
import { Loaded, Loading } from '../../components/ui/states';
import { HOUR } from '../../lib/dates';
import { forecastTime } from '../../lib/glucose';
import { fromReadings } from '../glucose/series';
import { useCopy } from '../i18n/useLocale';
import { useRecentReadings } from './useNowData';

// The library that draws the charts is the biggest file of the portal. The value of now does not wait for it.
const GlucoseChart = lazy(async () => ({ default: (await import('../glucose/GlucoseChart')).GlucoseChart }));

const copy = {
  pt: { title: 'Últimas horas', span: 'Quantas horas', hours: (n: string) => `${n} horas`, last: (n: string) => `Últimas ${n} horas`, more: 'Ver o histórico' },
  en: { title: 'Last hours', span: 'How many hours', hours: (n: string) => `${n} hours`, last: (n: string) => `Last ${n} hours`, more: 'See the history' },
};

type Props = { limits: GlucoseLimits; forecast: GlucosePrediction | null; now: number };

export function LastHours({ limits, forecast, now }: Props) {
  const t = useCopy(copy);
  const [chosen, setChosen] = useState<'3' | '24' | null>(null);
  // With nothing in 3 hours the day comes first: the values of a Dexcom account are always older than that.
  const recent = useRecentReadings(3, now).data?.items;
  const span = chosen ?? (recent && !recent.some((r) => Date.parse(r.measured_at) >= now - 3 * HOUR) ? '24' : '3');
  const readings = useRecentReadings(Number(span), now);
  const from = now - Number(span) * HOUR;
  return (
    <section className="sheet" aria-labelledby="last-hours">
      <header className="block__head">
        <h2 id="last-hours">{t.title}</h2>
        <Segmented
          label={t.span}
          options={(['3', '24'] as const).map((id) => ({ id, label: t.hours(id) }))}
          value={span}
          onChange={setChosen}
        />
      </header>
      <Loaded query={readings} tall>
        {({ items }) => (
          <Suspense fallback={<Loading tall />}>
            <GlucoseChart
              title={t.last(span)}
              line={fromReadings(items.filter((r) => Date.parse(r.measured_at) >= from))}
              limits={limits}
              from={from}
              to={forecast ? forecastTime(forecast) : now}
              forecast={forecast}
              updating={readings.isPlaceholderData}
            />
          </Suspense>
        )}
      </Loaded>
      <Link to="/portal/paciente/historico">{t.more}</Link>
    </section>
  );
}
