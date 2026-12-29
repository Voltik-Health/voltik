import type { GlucoseStats } from '../../api/types';
import { query } from '../../api/client';
import { ChartIcon } from '../../components/icons';
import { EmptyState, Loaded } from '../../components/ui/states';
import { daysToInstants, instantsToDays, periodText } from '../../lib/dates';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet } from '../portal/data';
import { before, compare, type Period } from './period';
import { StatsView } from './StatsView';

const pt = {
  words: {
    better: { dia: 'Melhor do que no dia anterior.', semana: 'Melhor do que na semana anterior.', mes: 'Melhor do que no mês anterior.', datas: 'Melhor do que nos dias anteriores.' },
    worse: { dia: 'Menos tempo no intervalo do que no dia anterior.', semana: 'Menos tempo no intervalo do que na semana anterior.', mes: 'Menos tempo no intervalo do que no mês anterior.', datas: 'Menos tempo no intervalo do que nos dias anteriores.' },
    same: { dia: 'Parecido com o dia anterior.', semana: 'Parecido com a semana anterior.', mes: 'Parecido com o mês anterior.', datas: 'Parecido com os dias anteriores.' },
  },
  none: 'Ainda sem dados',
  noneAbout: 'Quando houver leituras nestas datas, o resumo aparece aqui.',
};
const en: typeof pt = {
  words: {
    better: { dia: 'Better than the day before.', semana: 'Better than the week before.', mes: 'Better than the month before.', datas: 'Better than the days before.' },
    worse: { dia: 'Less time in range than the day before.', semana: 'Less time in range than the week before.', mes: 'Less time in range than the month before.', datas: 'Less time in range than the days before.' },
    same: { dia: 'Much like the day before.', semana: 'Much like the week before.', mes: 'Much like the month before.', datas: 'Much like the days before.' },
  },
  none: 'No data yet',
  noneAbout: 'Once there are readings on these dates, the summary shows up here.',
};

/** How the days of a period were, against as many days before it. */
export function PeriodSummary({ period }: { period: Period }) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const now = useGet<GlucoseStats>(`/v1/me/stats${query(daysToInstants(period.from, period.to))}`, { keep: true });
  const then = before(period);
  const past = useGet<GlucoseStats>(`/v1/me/stats${query(daysToInstants(then.from, then.to))}`);

  return (
    <Loaded
      query={now}
      tall
      isEmpty={(s) => s.readings_count === 0}
      empty={
        <EmptyState icon={<ChartIcon />} title={t.none}>
          {t.noneAbout}
        </EmptyState>
      }
    >
      {(stats) => {
        // Until the numbers of other days arrive, these are of the days before: they keep their dates, and are not compared.
        const shown = instantsToDays(stats.from, stats.to);
        const change = now.isPlaceholderData ? null : compare(stats.time_in_range_percent, past.data?.time_in_range_percent ?? null);
        const about = `${periodText(shown.from, shown.to, locale)}. ${change ? t.words[change][period.id] : ''}`;
        return <StatsView stats={stats} about={about} updating={now.isPlaceholderData} />;
      }}
    </Loaded>
  );
}
