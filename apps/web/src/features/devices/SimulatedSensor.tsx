import type { Device, DeviceCreate, Health } from '../../api/types';
import { SensorIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { useToast } from '../../components/ui/useToast';
import { SIMULATOR } from '../../lib/glucose';
import { useCopy } from '../i18n/useLocale';
import { useGet, useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { DEVICES } from './paths';

const pt = {
  connect: 'Ligar um sensor simulado',
  about: 'Para experimentar a Voltik sem um sensor verdadeiro: preenche os últimos 30 dias e manda um valor a cada 5 minutos.',
  done: 'Sensor simulado ligado',
};
const en: typeof pt = {
  connect: 'Connect a simulated sensor',
  about: 'To try Voltik without a real sensor: it fills in the last 30 days and sends a reading every 5 minutes.',
  done: 'Simulated sensor connected',
};

/** A sensor that does not exist, with values made up by the API. Not in production, where only real values belong. */
export function SimulatedSensor() {
  const t = useCopy({ pt, en });
  const toast = useToast();
  const health = useGet<Health>('/v1/health');
  const send = useSend<Device>(['/v1/me']); // it changes everything: values, metrics, alerts
  if (!health.data || health.data.environment === 'production') return null;

  function connect() {
    const body: DeviceCreate = { device_type: 'cgm_sensor', brand_model: SIMULATOR };
    send.mutate({ method: 'POST', path: DEVICES, body }, { onSuccess: () => toast(t.done) });
  }

  return (
    <>
      <Button icon={<SensorIcon />} busy={send.isPending} onClick={connect}>
        {t.connect}
      </Button>
      <p className="muted">{t.about}</p>
      <FormError error={send.error} />
    </>
  );
}
