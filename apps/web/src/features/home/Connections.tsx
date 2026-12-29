import type { DeviceList, GlucoseReading, HeartRateSample } from '../../api/types';
import { HeartPulseIcon, SensorIcon } from '../../components/icons';
import { Chip } from '../../components/ui/Chip';
import { RowLink } from '../../components/ui/RowLink';
import { Loaded } from '../../components/ui/states';
import { agoText, DAY } from '../../lib/dates';
import { currentSensor, daysToChange, sensorState, type SensorState } from '../../lib/glucose';
import { useNow } from '../../lib/useNow';
import { glucoseTexts } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
import { LIVE, LISTS, useGet } from '../portal/data';

const pt = {
  title: 'Ligações',
  sensor: 'Sensor de glicemia',
  noSensor: 'Ligue um sensor para ver os valores a chegar sozinhos.',
  change: (days: number) => (days < 0 ? 'Já passou a data de o trocar.' : days === 0 ? 'Trocar hoje.' : days === 1 ? 'Trocar amanhã.' : `Faltam ${days} dias para o trocar.`),
  heart: 'Ritmo cardíaco',
  noHeart: 'Sem valores recentes',
};
const en: typeof pt = {
  title: 'Connections',
  sensor: 'Glucose sensor',
  noSensor: 'Connect a sensor to see the readings arrive by themselves.',
  change: (days) => (days < 0 ? 'Its change date has passed.' : days === 0 ? 'Change it today.' : days === 1 ? 'Change it tomorrow.' : `${days} days until you change it.`),
  heart: 'Heart rate',
  noHeart: 'No recent readings',
};

const tones: Record<SensorState, 'ok' | 'stale' | 'high'> = { none: 'stale', connected: 'ok', warming_up: 'stale', waiting: 'stale', lost: 'high', ended: 'high' };
const DEVICES = '/portal/paciente/perfil/dispositivos';

export function Connections() {
  const t = useCopy({ pt, en });
  const names = useCopy(glucoseTexts).sensor;
  const locale = useLocale();
  const now = useNow();
  const devices = useGet<DeviceList>('/v1/me/devices', { every: LISTS });
  const latest = useGet<GlucoseReading | null>('/v1/me/glucose-readings/latest', { every: LIVE });
  const heart = useGet<HeartRateSample | null>('/v1/me/heart-rate/latest', { every: LIVE });
  // A heart rate of yesterday says nothing about now.
  const beat = heart.data && now - Date.parse(heart.data.measured_at) < DAY ? heart.data : null;
  return (
    <section className="block" aria-labelledby="connections">
      <h2 id="connections">{t.title}</h2>
      <Loaded query={devices}>
        {({ items }) => {
          const sensor = currentSensor(items);
          const fromSensor = latest.data && latest.data.source !== 'manual_fingerstick' ? latest.data.measured_at : (sensor?.last_synced_at ?? null);
          const state = sensorState(sensor, fromSensor, now);
          const days = sensor && state !== 'ended' ? daysToChange(sensor, now) : null;
          return (
            <ul className="rows">
              <li>
                <RowLink
                  to={DEVICES}
                  start={
                    <span className="badge">
                      <SensorIcon />
                    </span>
                  }
                  title={t.sensor}
                  end={<Chip tone={tones[state]}>{names[state]}</Chip>}
                >
                  {!sensor ? t.noSensor : days === null ? sensor.brand_model : t.change(days)}
                </RowLink>
              </li>
              <li>
                <RowLink
                  to={DEVICES}
                  start={
                    <span className="badge">
                      <HeartPulseIcon />
                    </span>
                  }
                  title={t.heart}
                >
                  {beat ? `${beat.bpm} bpm, ${agoText(beat.measured_at, now, locale)}` : t.noHeart}
                </RowLink>
              </li>
            </ul>
          );
        }}
      </Loaded>
    </section>
  );
}
