import { Link } from 'react-router';

import type { GlucoseReading, Patient } from '../../api/types';
import { CupIcon, DropIcon, RefreshIcon, RunIcon, SensorIcon, SyringeIcon, TargetIcon } from '../../components/icons';
import { Loaded } from '../../components/ui/states';
import { agoText, dayOf, timeText, whenText } from '../../lib/dates';
import { forecastAdvice, forecastTime, isLow, type GlucoseState } from '../../lib/glucose';
import { GlucoseRing } from '../glucose/GlucoseRing';
import { glucoseTexts } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
import { LastHours } from './LastHours';
import { useNowData } from './useNowData';
import { Warnings } from './Warnings';

const pt = {
  sentence: {
    critical_low: 'Valor muito baixo', low: 'Valor baixo', in_range: 'Dentro do intervalo', high: 'Acima do intervalo', critical_high: 'Valor muito alto', stale: 'Sem valores recentes',
  } satisfies Record<GlucoseState, string>,
  none: 'Ainda sem leituras',
  held: 'Volte a fazer uma picada',
  mayDrop: 'Risco de valor baixo',
  mayRise: 'Risco de valor alto',
  source: { cgm_sensor: 'Sensor de glicemia', manual_fingerstick: 'Picada no dedo', healthkit_sync: 'Valor sincronizado', health_connect_sync: 'Valor sincronizado' } satisfies Record<GlucoseReading['source'], string>,
  range: (min: number, max: number) => `O seu intervalo: ${min} a ${max} mg/dL`,
  forecast: (value: number, time: string) => `Cerca de ${value} às ${time}.`,
  experimental: 'Previsão experimental. Não a use para decidir doses.',
  meal: 'Registar refeição',
  insulin: 'Insulina',
  activity: 'Atividade',
  prick: 'Picada',
  log: 'Registar',
};
const en: typeof pt = {
  sentence: { critical_low: 'Very low value', low: 'Low value', in_range: 'In range', high: 'Above range', critical_high: 'Very high value', stale: 'No recent readings' },
  none: 'No readings yet',
  held: 'Do another finger-prick',
  mayDrop: 'Risk of a low',
  mayRise: 'Risk of a high',
  source: { cgm_sensor: 'Glucose sensor', manual_fingerstick: 'Finger-prick', healthkit_sync: 'Synced reading', health_connect_sync: 'Synced reading' },
  range: (min, max) => `Your range: ${min} to ${max} mg/dL`,
  forecast: (value, time) => `About ${value} at ${time}.`,
  experimental: 'Experimental forecast. Do not use it to decide doses.',
  meal: 'Log a meal',
  insulin: 'Insulin',
  activity: 'Activity',
  prick: 'Finger-prick',
  log: 'Log',
};

/** The value of now: the ring, one sentence that says how it is, where it comes from, the forecast and what can be logged. */
export function NowSection({ limits }: { limits: Patient }) {
  const t = useCopy({ pt, en });
  const names = useCopy(glucoseTexts);
  const locale = useLocale();
  const data = useNowData(limits);
  const { now, latest, held, shown, state, forecast } = data;
  const advice = forecast && forecastAdvice(forecast, state, limits);

  function sentence() {
    if (!shown) return t.none;
    if (held && (state === 'in_range' || state === 'high')) return t.held;
    if (advice === 'may_drop') return t.mayDrop;
    if (advice === 'may_rise') return t.mayRise;
    return t.sentence[state];
  }

  return (
    <Loaded query={latest} tall>
      {() => (
        <>
          <Warnings {...data} limits={limits} advice={advice} />
          <section className="hero" aria-labelledby="now">
            <div className="hero__text">
              <h2 id="now">{sentence()}</h2>
              <ul className="facts">
                {shown && (
                  <li>
                    {shown.source === 'manual_fingerstick' ? <DropIcon /> : shown.source === 'cgm_sensor' ? <SensorIcon /> : <RefreshIcon />}
                    {t.source[shown.source]}, {state === 'stale' && dayOf(shown.measured_at) !== dayOf(now) ? whenText(shown.measured_at, locale) : agoText(shown.measured_at, now, locale)}
                  </li>
                )}
                <li>
                  <TargetIcon />
                  {t.range(limits.target_min_mg_dl, limits.target_max_mg_dl)}
                </li>
              </ul>
              {/* Whoever is already low needs to know what to do now, not a forecast. */}
              {forecast && !isLow(state) && (
                <p className="hero__forecast">
                  <strong>{t.forecast(forecast.predicted_mg_dl, timeText(forecastTime(forecast)))}</strong> {t.experimental}
                </p>
              )}
              <nav className="actions" aria-label={t.log}>
                <Link className="button button--big" to="/portal/paciente/diario/refeicao">
                  <CupIcon />
                  {t.meal}
                </Link>
                <Link className="button button--soft button--big" to="/portal/paciente/diario?registar=insulina">
                  <SyringeIcon />
                  {t.insulin}
                </Link>
                <Link className="button button--soft button--big" to="/portal/paciente/diario?registar=atividade">
                  <RunIcon />
                  {t.activity}
                </Link>
                <Link className="button button--soft button--big" to="/portal/paciente/diario?registar=picada">
                  <DropIcon />
                  {t.prick}
                </Link>
              </nav>
            </div>
            <GlucoseRing value={shown?.value_mg_dl ?? null} state={state} trend={shown?.trend} />
            {/* Read out when it changes. The ring and the sentence say the same to whoever sees them. */}
            <p className="sr-only" role="status">
              {shown && `${shown.value_mg_dl} mg/dL, ${names.states[state]}, ${names.trends[shown.trend]}`}
            </p>
          </section>
          <LastHours limits={limits} forecast={forecast} now={now} />
        </>
      )}
    </Loaded>
  );
}
