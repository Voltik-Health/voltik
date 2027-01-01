import type { AlertType, GlucoseTrend } from '../../api/types';
import type { Tone } from '../../components/ui/Chip';
import type { Alert } from '../../api/types';
import type { GlucoseState, SensorState } from '../../lib/glucose';

// The same words as the Android app.
const pt = {
  states: {
    critical_low: 'Muito baixo', low: 'Baixo', in_range: 'Dentro do intervalo', high: 'Acima do intervalo', critical_high: 'Muito alto', stale: 'Dados desatualizados',
  } satisfies Record<GlucoseState, string>,
  trends: {
    rising_fast: 'a subir depressa', rising: 'a subir', stable: 'estável', falling: 'a baixar', falling_fast: 'a baixar depressa', unknown: '',
  } satisfies Record<GlucoseTrend, string>,
  sensor: {
    none: 'Ainda sem sensor', connected: 'Ligado', warming_up: 'A aquecer', waiting: 'À espera de valores', lost: 'Sem ligação', ended: 'Terminou',
    delayed: 'Conta ligada', signed_out: 'Conta desligada',
  } satisfies Record<SensorState, string>,
  alerts: {
    predicted_low: 'Risco de valor baixo', predicted_high: 'Risco de valor alto', critical_low: 'Valor muito baixo', critical_high: 'Valor muito alto',
    sensor_disconnected: 'Sensor sem ligação', sensor_expiring: 'Sensor quase no fim',
  } satisfies Record<AlertType, string>,
  accountOff: 'Conta Dexcom desligada',
  noReadings: 'Ainda sem leituras',
  /** The state as the title of a page. */
  sentences: {
    critical_low: 'Valor muito baixo', low: 'Valor baixo', in_range: 'Dentro do intervalo', high: 'Acima do intervalo', critical_high: 'Valor muito alto', stale: 'Sem valores recentes',
  } satisfies Record<GlucoseState, string>,
  mayDrop: 'Risco de valor baixo',
  mayRise: 'Risco de valor alto',
};

const en: typeof pt = {
  states: {
    critical_low: 'Very low', low: 'Low', in_range: 'In range', high: 'Above range', critical_high: 'Very high', stale: 'Out-of-date data',
  },
  trends: {
    rising_fast: 'rising fast', rising: 'rising', stable: 'steady', falling: 'falling', falling_fast: 'falling fast', unknown: '',
  },
  sensor: {
    none: 'No sensor yet', connected: 'Connected', warming_up: 'Warming up', waiting: 'Waiting for readings', lost: 'Disconnected', ended: 'Ended',
    delayed: 'Account connected', signed_out: 'Account disconnected',
  },
  alerts: {
    predicted_low: 'Risk of a low', predicted_high: 'Risk of a high', critical_low: 'Very low value', critical_high: 'Very high value',
    sensor_disconnected: 'Sensor disconnected', sensor_expiring: 'Sensor about to end',
  },
  accountOff: 'Dexcom account disconnected',
  noReadings: 'No readings yet',
  sentences: {
    critical_low: 'Very low value', low: 'Low value', in_range: 'In range', high: 'Above range', critical_high: 'Very high value', stale: 'No recent readings',
  },
  mayDrop: 'Risk of a low',
  mayRise: 'Risk of a high',
};

export const glucoseTexts = { pt, en };

/** The name of an alert. The one about a Dexcom account has the type of a sensor that stopped, and its text says which it is. */
export const alertName = (texts: typeof pt, { alert_type, message }: Pick<Alert, 'alert_type' | 'message'>) =>
  alert_type === 'sensor_disconnected' && message.includes('Dexcom') ? texts.accountOff : texts.alerts[alert_type];

export const toneOf: Record<GlucoseState, Tone> = {
  critical_low: 'low', low: 'low', in_range: 'ok', high: 'high', critical_high: 'high', stale: 'stale',
};

export const sensorToneOf: Record<SensorState, Tone> = {
  none: 'stale', connected: 'ok', warming_up: 'stale', waiting: 'stale', lost: 'high', ended: 'high', delayed: 'ok', signed_out: 'high',
};
