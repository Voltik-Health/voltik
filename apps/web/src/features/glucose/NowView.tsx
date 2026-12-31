import type { ReactNode } from 'react';

import type { GlucosePrediction, GlucoseTrend } from '../../api/types';
import { timeText } from '../../lib/dates';
import { forecastTime, type GlucoseState } from '../../lib/glucose';
import { useCopy } from '../i18n/useLocale';
import { GlucoseRing } from './GlucoseRing';
import { glucoseTexts } from './texts';

type Props = {
  /** One sentence that says how it is. */
  sentence: string;
  value: number | null;
  state: GlucoseState;
  trend?: GlucoseTrend;
  /** Under the sentence: what each page has to say about it. */
  children: ReactNode;
};

/** The value of now: the ring, and the words that say the same. */
export function NowView({ sentence, value, state, trend, children }: Props) {
  const t = useCopy(glucoseTexts);
  return (
    <section className="now" aria-labelledby="now">
      <div className="now__text">
        <h2 id="now">{sentence}</h2>
        {children}
      </div>
      <GlucoseRing value={value} state={state} trend={trend} />
      {/* Read out when it changes. */}
      <p className="sr-only" role="status">
        {value !== null && `${value} mg/dL, ${t.states[state]}, ${t.trends[trend ?? 'unknown']}`}
      </p>
    </section>
  );
}

const copy = {
  pt: { about: (value: number, time: string) => `Cerca de ${value} às ${time}.`, experimental: 'Previsão experimental. Não a use para decidir doses.' },
  en: { about: (value: number, time: string) => `About ${value} at ${time}.`, experimental: 'Experimental forecast. Do not use it to decide doses.' },
};

/** The forecast in one line. It always says that it is experimental. */
export function ForecastText({ forecast }: { forecast: GlucosePrediction }) {
  const t = useCopy(copy);
  return (
    <p className="now__forecast">
      <strong>{t.about(forecast.predicted_mg_dl, timeText(forecastTime(forecast)))}</strong> {t.experimental}
    </p>
  );
}
