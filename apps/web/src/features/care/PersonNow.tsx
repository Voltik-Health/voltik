import type { GlucoseLimits, PatientDashboard } from '../../api/types';
import { ClockIcon, HeartPulseIcon, TargetIcon } from '../../components/icons';
import { Banner } from '../../components/ui/Banner';
import { agoText, HOUR } from '../../lib/dates';
import { currentForecast, forecastAdvice, isLow, snapshotState } from '../../lib/glucose';
import { ForecastText, NowView } from '../glucose/NowView';
import { glucoseTexts } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';

const pt = {
  measured: (when: string) => `Última leitura ${when}`,
  range: (min: number, max: number) => `Intervalo desta pessoa: ${min} a ${max} mg/dL`,
  heart: (bpm: number, when: string) => `${bpm} batimentos por minuto, ${when}`,
  risk: 'Agora está no intervalo, mas pode baixar',
  riskAbout: 'Ligue-lhe e peça que faça uma picada.',
};
const en: typeof pt = {
  measured: (when) => `Last reading ${when}`,
  range: (min, max) => `This person’s range: ${min} to ${max} mg/dL`,
  heart: (bpm, when) => `${bpm} beats per minute, ${when}`,
  risk: 'In range now, but it may drop',
  riskAbout: 'Call and ask for a finger-prick.',
};

/** An older heart rate says nothing about now. */
const HEART_RATE_FOR = 3 * HOUR;

/** How a followed person is now, for who can see their values. */
export function PersonNow({ person, limits, now }: { person: PatientDashboard; limits: GlucoseLimits; now: number }) {
  const t = useCopy({ pt, en });
  const names = useCopy(glucoseTexts);
  const locale = useLocale();
  const { latest_glucose: latest, latest_heart_rate: heart } = person;
  const state = snapshotState(latest, now);
  const forecast = state === 'stale' ? null : currentForecast(person.latest_prediction, null, limits, now);
  const advice = forecast && forecastAdvice(forecast, state, limits);
  const sentence = !latest ? names.noReadings : advice === 'may_drop' ? names.mayDrop : advice === 'may_rise' ? names.mayRise : names.sentences[state];
  return (
    <>
      {advice === 'may_drop' && state === 'in_range' && (
        <Banner tone="high" title={t.risk}>
          <p>{t.riskAbout}</p>
        </Banner>
      )}
      <NowView sentence={sentence} value={latest?.value_mg_dl ?? null} state={state} trend={latest?.trend}>
        <ul className="facts">
          {latest && (
            <li>
              <ClockIcon />
              {t.measured(agoText(latest.measured_at, now, locale))}
            </li>
          )}
          <li>
            <TargetIcon />
            {t.range(limits.target_min_mg_dl, limits.target_max_mg_dl)}
          </li>
          {heart && now - Date.parse(heart.measured_at) < HEART_RATE_FOR && (
            <li>
              <HeartPulseIcon />
              {t.heart(heart.bpm, agoText(heart.measured_at, now, locale))}
            </li>
          )}
        </ul>
        {forecast && !isLow(state) && <ForecastText forecast={forecast} />}
      </NowView>
    </>
  );
}
