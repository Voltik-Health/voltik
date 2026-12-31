import type { UseQueryResult } from '@tanstack/react-query';

import type { ClinicalRecord } from '../../api/types';
import { ChartIcon } from '../../components/icons';
import { Segmented } from '../../components/ui/Segmented';
import { EmptyState, Loaded } from '../../components/ui/states';
import { dayOf, instantsToDays, periodText } from '../../lib/dates';
import { num } from '../../lib/numbers';
import { useNow } from '../../lib/useNow';
import { GlucoseChart } from '../glucose/GlucoseChart';
import { lineOf, typicalDay } from '../glucose/series';
import { TypicalDayChart } from '../glucose/TypicalDayChart';
import { DatesForm } from '../history/DatesForm';
import { daysOf } from '../history/period';
import { StatsView } from '../history/StatsView';
import { useCopy, useLocale } from '../i18n/useLocale';
import { CHOICES, type Choice, type Days } from './period';

const pt = {
  title: 'Resumo',
  which: 'Que dias',
  choices: { 7: '7 dias', 14: '14 dias', 30: '30 dias', datas: 'Datas' } satisfies Record<Choice, string>,
  about: (days: string, percent: string) => `${days}, com leituras em ${percent}% do tempo.`,
  typical: 'Dia típico',
  line: 'Ao longo dos dias',
  none: 'Sem leituras nestes dias',
  noneAbout: 'Escolha outros dias.',
};
const en: typeof pt = {
  title: 'Summary',
  which: 'Which days',
  choices: { 7: '7 days', 14: '14 days', 30: '30 days', datas: 'Dates' },
  about: (days, percent) => `${days}, with readings for ${percent}% of the time.`,
  typical: 'Typical day',
  line: 'Over the days',
  none: 'No readings on these days',
  noneAbout: 'Choose other days.',
};

type Props = {
  record: UseQueryResult<ClinicalRecord>;
  period: Days;
  /** Other days were chosen: what goes to the address of the page. */
  onChange: (params: Record<string, string>) => void;
};

/** The days that the clinician chose, in the shape of the clinical reports: the figures, a typical day and all the days. */
export function PatientPeriod({ record, period, onChange }: Props) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const today = dayOf(useNow());
  const { id, from, to } = period;
  return (
    <section className="block period" aria-labelledby="period">
      <header className="block__head">
        <h2 id="period">{t.title}</h2>
        <Segmented label={t.which} options={CHOICES.map((choice) => ({ id: choice, label: t.choices[choice] }))} value={id} onChange={(dias) => onChange({ dias })} />
      </header>
      {id === 'datas' && <DatesForm key={`${from} ${to}`} from={from} to={to} today={today} onChange={(de, ate) => onChange({ dias: 'datas', de, ate })} />}
      <Loaded
        query={record}
        tall
        isEmpty={({ stats }) => stats.readings_count === 0}
        empty={
          <EmptyState icon={<ChartIcon />} title={t.none}>
            {t.noneAbout}
          </EmptyState>
        }
      >
        {({ stats, glucose_series: series, profile, from: start, to: end }) => {
          // The days are those of the answer: until the new ones arrive, the numbers on the screen are of the days before.
          const shown = instantsToDays(start, end);
          const days = periodText(shown.from, shown.to, locale);
          const updating = record.isPlaceholderData;
          const hours = typicalDay(series);
          return (
            <>
              <StatsView clinical stats={stats} about={t.about(days, num(stats.coverage_percent, locale, 0))} updating={updating} />
              <div className="sheet">
                <div className="cols">
                  {hours && (
                    <section className="block" aria-labelledby="typical">
                      <h3 id="typical">{t.typical}</h3>
                      <TypicalDayChart title={`${t.typical}, ${days}`} hours={hours} limits={profile} updating={updating} />
                    </section>
                  )}
                  <section className="block" aria-labelledby="line">
                    <h3 id="line">{t.line}</h3>
                    <GlucoseChart
                      title={days}
                      line={lineOf(series, daysOf(shown))}
                      limits={profile}
                      from={Date.parse(start)}
                      to={Date.parse(end)}
                      updating={updating}
                    />
                  </section>
                </div>
              </div>
            </>
          );
        }}
      </Loaded>
    </section>
  );
}
