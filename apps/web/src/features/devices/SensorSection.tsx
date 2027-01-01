import { useState } from 'react';

import { CalendarIcon, ClockIcon, SensorIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { Chip } from '../../components/ui/Chip';
import { EmptyState } from '../../components/ui/states';
import { agoText } from '../../lib/dates';
import { SIMULATOR, type sensorInfo, type SensorState } from '../../lib/glucose';
import { useNow } from '../../lib/useNow';
import { glucoseTexts, sensorToneOf } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
import { ConnectDialog } from './ConnectDialog';
import { RemoveDialog } from './RemoveDialog';
import { SimulatedSensor } from './SimulatedSensor';
import { deviceName, deviceTexts } from './texts';

const pt = {
  none: 'Ainda não há um sensor ligado',
  last: (when: string) => `Última leitura ${when}`,
  connect: 'Ligar um sensor verdadeiro',
  change: 'Trocar de sensor',
  app: 'Ligar a app do telemóvel',
  remove: 'Desligar',
  /** What to do in each state. */
  about: {
    none: 'Quando houver, os valores e a data de troca aparecem aqui. Até lá, meça com uma picada.',
    connected: '',
    warming_up: 'Os valores aparecem quando acabar de aquecer. Até lá, meça com uma picada.',
    waiting: 'Ainda não chegou nenhum valor. Até lá, meça com uma picada.',
    lost: 'Aproxime o telemóvel do sensor. Se não voltar, meça com uma picada.',
    ended: 'Este sensor chegou ao fim. Troque-o e, até o novo dar valores, meça com uma picada.',
    delayed: 'Os valores vêm da sua conta Dexcom, cerca de 3 horas depois de medidos. Por isso a Voltik não avisa se estiverem baixos ou altos: continue a usar os alarmes da app da Dexcom.',
    signed_out: 'A Dexcom deixou de dar os valores à Voltik. Para voltarem a chegar, abra Dispositivos na app Voltik do telemóvel e entre outra vez na sua conta Dexcom.',
  } satisfies Record<SensorState, string>,
};
const en: typeof pt = {
  none: 'No sensor connected yet',
  last: (when) => `Last reading ${when}`,
  connect: 'Connect a real sensor',
  change: 'Change the sensor',
  app: 'Connect the app on the phone',
  remove: 'Disconnect',
  about: {
    none: 'Once there is one, its readings and change date appear here. Until then, use a finger-prick.',
    connected: '',
    warming_up: 'Readings appear once it has warmed up. Until then, use a finger-prick.',
    waiting: 'No reading has arrived yet. Until then, use a finger-prick.',
    lost: 'Bring the phone close to the sensor. If it does not come back, use a finger-prick.',
    ended: 'This sensor has reached its end. Change it and use a finger-prick until the new one sends readings.',
    delayed: 'Readings come from your Dexcom account, about 3 hours after they are measured. So Voltik does not warn you if they are low or high: keep using the alarms of the Dexcom app.',
    signed_out: 'Dexcom stopped giving the readings to Voltik. To get them back, open Devices in the Voltik app on your phone and sign in to your Dexcom account again.',
  },
};

/** The sensor in use: how it is, its last reading and when to change it. Without one, the ways to connect it. */
export function SensorSection({ sensor, state, last, days }: ReturnType<typeof sensorInfo>) {
  const t = useCopy({ pt, en });
  const states = useCopy(glucoseTexts).sensor;
  const texts = useCopy(deviceTexts);
  const locale = useLocale();
  const now = useNow();
  const [open, setOpen] = useState<'connect' | 'app' | 'remove' | null>(null);
  const close = () => setOpen(null);

  return (
    <section className="sheet" aria-label={texts.types.cgm_sensor}>
      {sensor ? (
        <>
          <div className="block__head">
            <h2>{texts.types.cgm_sensor}</h2>
            <Chip tone={sensorToneOf[state]}>{states[state]}</Chip>
          </div>
          <p className="lede">{deviceName(sensor, texts)}</p>
          <ul className="facts">
            {last && (
              <li>
                <ClockIcon /> {t.last(agoText(last, now, locale))}
              </li>
            )}
            {days !== null && (
              <li>
                <CalendarIcon /> {texts.change(days)}
              </li>
            )}
          </ul>
          {t.about[state] && <p>{t.about[state]}</p>}
          <div className="actions">
            {state !== 'connected' && state !== 'ended' && !sensor.connected_account && sensor.brand_model !== SIMULATOR && <Button onClick={() => setOpen('app')}>{t.app}</Button>}
            <Button look="soft" onClick={() => setOpen('connect')}>
              {t.change}
            </Button>
            <Button look="quiet" onClick={() => setOpen('remove')}>
              {t.remove}
            </Button>
          </div>
        </>
      ) : (
        <EmptyState
          icon={<SensorIcon />}
          title={t.none}
          action={
            <>
              <SimulatedSensor />
              <Button look="soft" onClick={() => setOpen('connect')}>
                {t.connect}
              </Button>
            </>
          }
        >
          {t.about.none}
        </EmptyState>
      )}
      {open === 'connect' && <ConnectDialog old={sensor} onClose={close} />}
      {open === 'app' && sensor && <ConnectDialog old={null} sensor={sensor} onClose={close} />}
      {open === 'remove' && sensor && <RemoveDialog device={sensor} onClose={close} />}
    </section>
  );
}
