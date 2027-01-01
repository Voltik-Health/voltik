import { Link } from 'react-router';

import type { Alert, AlertType, DeviceList, GlucoseLimits, GlucosePrediction, GlucoseReading } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { Banner } from '../../components/ui/Banner';
import type { Tone } from '../../components/ui/Chip';
import { timeText, whenText } from '../../lib/dates';
import { currentSensor, isLow, type ForecastAdvice, type GlucoseState } from '../../lib/glucose';
import { useAcknowledge } from '../alerts/useAcknowledge';
import { alertName, glucoseTexts } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
import { LISTS, useGet } from '../portal/data';

/** What asks for attention now. 'none' is an account that never had a value. */
type Happening = 'low' | 'high' | 'stale' | 'none' | 'may_drop' | 'may_rise';
/** There is no value of now because they come from a Dexcom account: late as always, or no longer coming. */
type Account = 'account_late' | 'account_off';

const pt = {
  now: {
    low: { title: 'Trate agora do valor baixo', body: 'Siga o plano que combinou com o seu médico e volte a medir.' },
    high: { title: 'O valor está muito alto', body: 'Siga o que combinou com o seu médico para valores muito altos.' },
    stale: { title: 'O sensor deixou de responder', body: 'Aproxime o telemóvel do sensor. Se não voltar, meça com uma picada.' },
    account_late: { title: 'Sem valores de agora', body: 'A Dexcom só dá os valores à Voltik cerca de 3 horas depois. Para saber como está agora, veja a app da Dexcom ou meça com uma picada.' },
    account_off: { title: 'Volte a ligar a conta Dexcom', body: 'A Dexcom deixou de dar os valores à Voltik. Entre outra vez na sua conta, na app Voltik do telemóvel, em Dispositivos.' },
    none: { title: 'Ainda não há valores', body: 'Meça com uma picada e registe o valor aqui, ou ligue um sensor.' },
    may_drop: { title: 'Agora está no intervalo, mas pode baixar', body: 'Tenha açúcar à mão.' },
    may_rise: { title: 'Pode ficar acima do intervalo', body: '' },
  } satisfies Record<Happening | Account, { title: string; body: string }>,
  mayDropHigh: 'Pode baixar muito na próxima meia hora',
  help: 'Se não melhorar, ou se ficar confuso ou sem forças, ligue para o 112.',
  held: (time: string, value: number) => `A picada das ${time} deu ${value} mg/dL.`,
  sensorLate: (value: number) => `O sensor mostra ${value}, mas pode vir atrasado: guie-se pela picada.`,
  between: (low: number, high: number) => `Entre ${low} e ${high} mg/dL. Previsão experimental: não a use para decidir doses.`,
  prick: 'Registar picada',
  sensor: 'Ligar um sensor',
  call: 'Ligar 112',
  pending: (when: string) => `Alerta por ver · ${when}`,
  acknowledge: 'Já vi',
  all: 'Ver alertas',
};
const en: typeof pt = {
  now: {
    low: { title: 'Treat the low now', body: 'Follow the plan agreed with your doctor and measure again.' },
    high: { title: 'Your glucose is very high', body: 'Follow what you agreed with your doctor for very high values.' },
    stale: { title: 'The sensor stopped responding', body: 'Bring the phone close to the sensor. If it does not return, use a finger-prick.' },
    account_late: { title: 'No current readings', body: 'Dexcom only gives the readings to Voltik about 3 hours later. To know how you are now, check the Dexcom app or use a finger-prick.' },
    account_off: { title: 'Connect your Dexcom account again', body: 'Dexcom stopped giving the readings to Voltik. Sign in to your account again in the Voltik app on your phone, in Devices.' },
    none: { title: 'There are no readings yet', body: 'Measure with a finger-prick and log the value here, or connect a sensor.' },
    may_drop: { title: 'In range now, but it may go low', body: 'Keep sugar at hand.' },
    may_rise: { title: 'It may go above your range', body: '' },
  },
  mayDropHigh: 'It may drop a lot in the next half hour',
  help: 'If you do not get better, or feel confused or weak, call 112.',
  held: (time, value) => `The finger-prick at ${time} was ${value} mg/dL.`,
  sensorLate: (value) => `The sensor shows ${value}, but it can run behind: go by the finger-prick.`,
  between: (low, high) => `Between ${low} and ${high} mg/dL. Experimental forecast: do not use it to decide doses.`,
  prick: 'Log a finger-prick',
  sensor: 'Connect a sensor',
  call: 'Call 112',
  pending: (when) => `Alert not seen yet · ${when}`,
  acknowledge: 'Got it',
  all: 'See alerts',
};

const TONES: Record<Happening, Tone> = { low: 'low', high: 'high', stale: 'stale', none: 'stale', may_drop: 'high', may_rise: 'high' };
/** What each alert is about, so that the alert and what is happening are not told twice. */
const ABOUT: Record<AlertType, Happening | null> = {
  critical_low: 'low', predicted_low: 'may_drop', critical_high: 'high', predicted_high: 'may_rise', sensor_disconnected: 'stale', sensor_expiring: null,
};

type Props = {
  limits: GlucoseLimits;
  state: GlucoseState;
  shown: GlucoseReading | null;
  held: GlucoseReading | null;
  latest: { data?: GlucoseReading | null };
  forecast: GlucosePrediction | null;
  advice: ForecastAdvice;
  alert: Alert | null;
};

/** The most serious first. A finger-prick that is `held` counts as much as the value of now. */
function whatHappens({ limits, state, shown, held, advice }: Props): Happening | null {
  if (isLow(state) || (held && held.value_mg_dl < limits.target_min_mg_dl)) return 'low';
  if (state === 'critical_high' || held) return 'high';
  if (state === 'stale') return shown ? 'stale' : 'none';
  return advice === 'may_drop' || advice === 'may_rise' ? advice : null;
}

/** What needs attention, above everything else: what happens now, and the alert that nobody saw yet. */
export function Warnings(props: Props) {
  const { limits, state, held, latest, forecast, alert } = props;
  const t = useCopy({ pt, en });
  const texts = useCopy(glucoseTexts);
  const locale = useLocale();
  const { acknowledge, busy } = useAcknowledge();

  const devices = useGet<DeviceList>('/v1/me/devices', { every: LISTS });
  const sensor = currentSensor(devices.data?.items ?? []);
  const now = whatHappens(props);
  const told = (now === 'stale' || now === 'none') && sensor?.connected_account ? (sensor.connection_status === 'disconnected' ? 'account_off' : 'account_late') : now;
  const veryLow = state === 'critical_low' || (held !== null && held.value_mg_dl <= limits.critical_low_mg_dl);
  const last = latest.data;

  const seen = alert && (
    <>
      <Button look="soft" busy={busy} onClick={() => acknowledge(alert)}>
        {t.acknowledge}
      </Button>
      <Link className="button button--quiet" to="/portal/paciente/alertas">
        {t.all}
      </Link>
    </>
  );
  const sameThing = alert !== null && ABOUT[alert.alert_type] === now;
  const about = alert && (
    <p>
      {t.pending(whenText(alert.triggered_at, locale))}
      {alert.source_value_mg_dl !== null && ` · ${alert.source_value_mg_dl} mg/dL`}
    </p>
  );

  return (
    <>
      {now && told && (
        <Banner
          tone={TONES[now]}
          title={now === 'may_drop' && state !== 'in_range' ? t.mayDropHigh : t.now[told].title}
          urgent={now === 'low' || now === 'high'}
          actions={
            <>
              {sameThing && seen}
              <Link className="button button--soft" to="/portal/paciente/diario?registar=picada">
                {t.prick}
              </Link>
              {told === 'none' && (
                <Link className="button button--soft" to="/portal/paciente/perfil/dispositivos">
                  {t.sensor}
                </Link>
              )}
              {veryLow && (
                <a className="button button--danger" href="tel:112">
                  {t.call}
                </a>
              )}
            </>
          }
        >
          <p>
            {t.now[told].body} {held && t.held(timeText(held.measured_at), held.value_mg_dl)} {held && last && last.id !== held.id && t.sensorLate(last.value_mg_dl)}{' '}
            {forecast && now.startsWith('may') && t.between(forecast.ci_low_mg_dl, forecast.ci_high_mg_dl)}
          </p>
          {veryLow && <p>{t.help}</p>}
          {sameThing && about}
        </Banner>
      )}
      {alert && !sameThing && (
        <Banner tone={alert.severity === 'critical' ? 'low' : 'high'} title={alertName(texts, alert)} actions={seen}>
          {about}
        </Banner>
      )}
    </>
  );
}
