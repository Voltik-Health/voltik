import type { GlucoseStats } from '../../api/types';
import { query } from '../../api/client';
import { ChartIcon } from '../../components/icons';
import { Banner } from '../../components/ui/Banner';
import { Figure } from '../../components/ui/Figure';
import { EmptyState, Loaded } from '../../components/ui/states';
import { daysToInstants, periodText } from '../../lib/dates';
import { num } from '../../lib/numbers';
import { RangeBar } from '../glucose/RangeBar';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet } from '../portal/data';
import { before, compare, type Period } from './period';

const pt = {
  inRange: (percent: string) => `${percent}% do tempo no intervalo`,
  words: {
    better: { dia: 'Melhor do que no dia anterior.', semana: 'Melhor do que na semana anterior.', mes: 'Melhor do que no mês anterior.', datas: 'Melhor do que nos dias anteriores.' },
    worse: { dia: 'Menos tempo no intervalo do que no dia anterior.', semana: 'Menos tempo no intervalo do que na semana anterior.', mes: 'Menos tempo no intervalo do que no mês anterior.', datas: 'Menos tempo no intervalo do que nos dias anteriores.' },
    same: { dia: 'Parecido com o dia anterior.', semana: 'Parecido com a semana anterior.', mes: 'Parecido com o mês anterior.', datas: 'Parecido com os dias anteriores.' },
  },
  mean: 'Média',
  lows: 'Valores baixos',
  highs: 'Valores altos',
  episodes: 'vezes, por 15 minutos ou mais',
  few: 'Há poucas leituras nestes dias. Estes números podem não mostrar o que aconteceu.',
  none: 'Ainda sem dados',
  noneAbout: 'Quando houver leituras nestas datas, o resumo aparece aqui.',
};
const en: typeof pt = {
  inRange: (percent) => `${percent}% of the time in range`,
  words: {
    better: { dia: 'Better than the day before.', semana: 'Better than the week before.', mes: 'Better than the month before.', datas: 'Better than the days before.' },
    worse: { dia: 'Less time in range than the day before.', semana: 'Less time in range than the week before.', mes: 'Less time in range than the month before.', datas: 'Less time in range than the days before.' },
    same: { dia: 'Much like the day before.', semana: 'Much like the week before.', mes: 'Much like the month before.', datas: 'Much like the days before.' },
  },
  mean: 'Average',
  lows: 'Lows',
  highs: 'Highs',
  episodes: 'times, for 15 minutes or more',
  few: 'There are few readings on these days. These numbers may not show what happened.',
  none: 'No data yet',
  noneAbout: 'Once there are readings on these dates, the summary shows up here.',
};

/** Below this share of the time with readings, the figures are not reliable. */
const ENOUGH = 70;

/** The period in one sentence, its figures and the time in each range, against as many days before it. */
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
        const change = compare(stats.time_in_range_percent, past.data?.time_in_range_percent ?? null);
        return (
          <section className="summary" aria-labelledby="summary" aria-busy={now.isPlaceholderData}>
            <div className="block">
              <h2 id="summary">{t.inRange(num(stats.time_in_range_percent ?? 0, locale, 0))}</h2>
              <p className="lede">
                {periodText(period.from, period.to, locale)}. {change && t.words[change][period.id]}
              </p>
              {stats.coverage_percent < ENOUGH && (
                <Banner tone="stale">
                  <p>{t.few}</p>
                </Banner>
              )}
              <dl className="figures">
                <Figure label={t.mean} value={stats.mean_glucose_mg_dl} unit="mg/dL" />
                <Figure label={t.lows} value={stats.hypo_episodes} note={t.episodes} />
                <Figure label={t.highs} value={stats.hyper_episodes} note={t.episodes} />
              </dl>
            </div>
            <RangeBar shares={stats} />
          </section>
        );
      }}
    </Loaded>
  );
}
