import { Link, useSearchParams } from 'react-router';

import type { GlucoseReadingPage, GlucoseSeries, Patient } from '../../api/types';
import { query } from '../../api/client';
import { DayPicker } from '../../components/ui/DayPicker';
import { PageHead } from '../../components/ui/PageHead';
import { Segmented } from '../../components/ui/Segmented';
import { Loaded } from '../../components/ui/states';
import { dayOf, daysToInstants, periodText, startOf, addDays } from '../../lib/dates';
import { useNow } from '../../lib/useNow';
import { GlucoseChart } from '../glucose/GlucoseChart';
import { fromReadings, lineOf, type Line } from '../glucose/series';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet } from '../portal/data';
import { DatesForm } from './DatesForm';
import { daysOf, periodFrom, type Period, type PeriodId } from './period';
import { PeriodSummary } from './PeriodSummary';
import { ReportList } from './ReportList';
import './history.css';

const pt = {
  title: 'Histórico',
  which: 'Que dias',
  periods: { dia: 'Dia', semana: 'Semana', mes: 'Mês', datas: 'Datas' } satisfies Record<PeriodId, string>,
  chart: 'Glicemia ao longo dos dias',
  chartDay: 'Glicemia ao longo do dia',
  diary: 'Ver o diário deste dia',
};
const en: typeof pt = {
  title: 'History',
  which: 'Which days',
  periods: { dia: 'Day', semana: 'Week', mes: 'Month', datas: 'Dates' },
  chart: 'Glucose over the days',
  chartDay: 'Glucose over the day',
  diary: 'See the diary of this day',
};

const PERIODS: PeriodId[] = ['dia', 'semana', 'mes', 'datas'];
const FIRST_DAY = '2020-01-01';

/** "Histórico": how the glucose was in a period, which is in the address, and the reports. */
export function HistoryPage() {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const [params, setParams] = useSearchParams();
  const today = dayOf(useNow());
  const period = periodFrom(params, today);
  const limits = useGet<Patient>('/v1/me/patient');
  const change = (next: Record<string, string>) => setParams(next, { replace: true });

  return (
    <div className="page">
      <PageHead title={t.title} about={periodText(period.from, period.to, locale)}>
        <Segmented label={t.which} options={PERIODS.map((id) => ({ id, label: t.periods[id] }))} value={period.id} onChange={(id) => change({ periodo: id })} />
        {period.id === 'dia' && <DayPicker day={period.from} today={today} min={FIRST_DAY} max={today} onChange={(dia) => change({ periodo: 'dia', dia })} />}
      </PageHead>
      {period.id === 'datas' && <DatesForm key={`${period.from} ${period.to}`} from={period.from} to={period.to} today={today} onChange={(de, ate) => change({ periodo: 'datas', de, ate })} />}

      <PeriodSummary period={period} />

      <section className="sheet" aria-labelledby="chart">
        <h2 id="chart">{period.id === 'dia' ? t.chartDay : t.chart}</h2>
        <Loaded query={limits} tall>
          {(mine) => <PeriodChart period={period} limits={mine} />}
        </Loaded>
        {period.id === 'dia' && <Link to={`/portal/paciente/diario?dia=${period.from}`}>{t.diary}</Link>}
      </section>

      <ReportList path="/v1/me/reports" period={period} />
    </div>
  );
}

/** Each reading in one or two days, the mean of each hour in a week, and the mean of each day in a longer period. */
function PeriodChart({ period, limits }: { period: Period; limits: Patient }) {
  const locale = useLocale();
  const now = useNow();
  const days = daysOf(period);
  const range = daysToInstants(period.from, period.to);
  const readings = useGet<GlucoseReadingPage>(days <= 2 ? `/v1/me/glucose-readings${query(range)}` : null, { keep: true });
  const series = useGet<GlucoseSeries>(days > 2 ? `/v1/me/glucose-readings/series${query({ ...range, resolution: '1h' })}` : null, { keep: true });

  const chart = (line: Line, updating: boolean) => (
    <GlucoseChart
      title={periodText(period.from, period.to, locale)}
      line={line}
      limits={limits}
      from={startOf(period.from).getTime()}
      to={days === 1 && period.to === dayOf(now) ? now : startOf(addDays(period.to, 1)).getTime()}
      height={320}
      updating={updating}
    />
  );

  return days <= 2 ? (
    <Loaded query={readings} tall>
      {({ items }) => chart(fromReadings(items), readings.isPlaceholderData)}
    </Loaded>
  ) : (
    <Loaded query={series} tall>
      {(data) => chart(lineOf(data, days), series.isPlaceholderData)}
    </Loaded>
  );
}
