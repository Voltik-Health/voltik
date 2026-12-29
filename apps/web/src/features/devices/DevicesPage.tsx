import type { DeviceList, GlucoseReading } from '../../api/types';
import { PageHead } from '../../components/ui/PageHead';
import { Loaded } from '../../components/ui/states';
import { sensorInfo } from '../../lib/glucose';
import { useNow } from '../../lib/useNow';
import { useCopy } from '../i18n/useLocale';
import { LIVE, together, useGet } from '../portal/data';
import { DeviceRow } from './DeviceRow';
import { DEVICES, LATEST } from './paths';
import { SensorSection } from './SensorSection';

const pt = {
  title: 'Dispositivos',
  back: 'Perfil',
  others: 'Outros dispositivos',
  onPhone: 'Os relógios, as pulseiras e os medidores de picada ligam-se na app Voltik para Android.',
};
const en: typeof pt = {
  title: 'Devices',
  back: 'Profile',
  others: 'Other devices',
  onPhone: 'Watches, bands and finger-prick meters are connected in the Voltik app for Android.',
};

/** The glucose sensor, and what else sends data to Voltik. */
export function DevicesPage() {
  const t = useCopy({ pt, en });
  const now = useNow();
  const devices = useGet<DeviceList>(DEVICES, { every: LIVE });
  const latest = useGet<GlucoseReading | null>(LATEST, { every: LIVE });
  return (
    <div className="page page--narrow">
      <PageHead title={t.title} back={{ to: '/portal/paciente/perfil', label: t.back }} />
      <Loaded query={together<[DeviceList, GlucoseReading | null]>(devices, latest)}>
        {([{ items }, last]) => (
          <>
            <SensorSection {...sensorInfo(items, last, now)} />
            <section className="block" aria-labelledby="other-devices">
              <h2 id="other-devices">{t.others}</h2>
              <ul className="rows">
                {items
                  .filter((device) => device.device_type !== 'cgm_sensor')
                  .map((device) => (
                    <DeviceRow key={device.id} device={device} now={now} />
                  ))}
              </ul>
              <p className="muted">{t.onPhone}</p>
            </section>
          </>
        )}
      </Loaded>
    </div>
  );
}
