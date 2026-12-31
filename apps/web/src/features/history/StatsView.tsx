import type { GlucoseStats } from '../../api/types';
import { Banner } from '../../components/ui/Banner';
import { Figure } from '../../components/ui/Figure';
import { num } from '../../lib/numbers';
import { RangeBar } from '../glucose/RangeBar';
import { useCopy, useLocale } from '../i18n/useLocale';
import './history.css';

const pt = {
  inRange: (percent: string) => `${percent}% do tempo no intervalo`,
  few: 'Há poucas leituras nestes dias. Estes números podem não mostrar o que aconteceu.',
  mean: 'Média',
  lows: 'Valores baixos',
  highs: 'Valores altos',
  episodes: 'vezes, por 15 minutos ou mais',
  sd: 'Desvio padrão',
  cv: 'Variação (CV)',
  gmi: 'GMI',
  gmiAbout: 'uma estimativa da HbA1c',
  gmiNone: 'precisa de 14 dias com leituras',
};
const en: typeof pt = {
  inRange: (percent) => `${percent}% of the time in range`,
  few: 'There are few readings on these days. These numbers may not show what happened.',
  mean: 'Average',
  lows: 'Lows',
  highs: 'Highs',
  episodes: 'times, for 15 minutes or more',
  sd: 'Standard deviation',
  cv: 'Variation (CV)',
  gmi: 'GMI',
  gmiAbout: 'an estimate of HbA1c',
  gmiNone: 'needs 14 days with readings',
};

/** Below this share of the time with readings, the figures are not reliable. */
const ENOUGH = 70;

type Props = {
  stats: GlucoseStats;
  /** Under the title: which days they are. */
  about: string;
  /** Other days are on their way: these stay, fainter. */
  updating: boolean;
  /** With the figures that only a clinician uses. */
  clinical?: boolean;
};

/** A period in one sentence, its figures and the time in each range. */
export function StatsView({ stats, about, updating, clinical = false }: Props) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const show = (value: number | null, unit = '', digits = 1) => (value === null ? '—' : num(value, locale, digits) + unit);
  return (
    <section className="summary" aria-labelledby="summary" aria-busy={updating}>
      <div className="block">
        <h2 id="summary">{t.inRange(show(stats.time_in_range_percent, '', 0))}</h2>
        <p className="lede">{about}</p>
        {stats.coverage_percent < ENOUGH && (
          <Banner tone="stale">
            <p>{t.few}</p>
          </Banner>
        )}
        <dl className="figures">
          <Figure label={t.mean} value={show(stats.mean_glucose_mg_dl)} unit="mg/dL" />
          {clinical && (
            <>
              <Figure label={t.gmi} value={show(stats.gmi_percent, '%')} note={stats.gmi_percent === null ? t.gmiNone : t.gmiAbout} />
              <Figure label={t.cv} value={show(stats.coefficient_of_variation_percent, '%')} />
              <Figure label={t.sd} value={show(stats.std_dev_mg_dl)} unit="mg/dL" />
            </>
          )}
          <Figure label={t.lows} value={stats.hypo_episodes} note={t.episodes} />
          <Figure label={t.highs} value={stats.hyper_episodes} note={t.episodes} />
        </dl>
      </div>
      <RangeBar shares={stats} />
    </section>
  );
}
