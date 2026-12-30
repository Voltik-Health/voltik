import type { DeviceList, GlucoseReading, HeartRateSample } from '../../api/types';
import { HeartPulseIcon, SensorIcon } from '../../components/icons';
import { Chip } from '../../components/ui/Chip';
import { RowLink } from '../../components/ui/RowLink';
import { Loaded } from '../../components/ui/states';
import { agoText, DAY } from '../../lib/dates';
import { sensorInfo } from '../../lib/glucose';
import { useNow } from '../../lib/useNow';
import { deviceName, deviceTexts } from '../devices/texts';
import { glucoseTexts, sensorToneOf } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
import { LIVE, LISTS, useGet } from '../portal/data';

const pt = {
  title: 'Ligações',
  noSensor: 'Ligue um sensor para ver os valores a chegar sozinhos.',
  heart: 'Ritmo cardíaco',
  noHeart: 'Sem valores recentes',
};
const en: typeof pt = {
  title: 'Connections',
  noSensor: 'Connect a sensor to see the readings arrive by themselves.',
  heart: 'Heart rate',
  noHeart: 'No recent readings',
};

const DEVICES = '/portal/paciente/perfil/dispositivos';

export function Connections() {
  const t = useCopy({ pt, en });
  const states = useCopy(glucoseTexts).sensor;
  const texts = useCopy(deviceTexts);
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
          const { sensor, state, days } = sensorInfo(items, latest.data, now);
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
                  title={texts.types.cgm_sensor}
                  end={
                    <Chip tone={sensorToneOf[state]} icon={state === 'none' ? <SensorIcon /> : undefined}>
                      {states[state]}
                    </Chip>
                  }
                >
                  {!sensor ? t.noSensor : days === null ? deviceName(sensor, texts) : `${texts.change(days)}.`}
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
