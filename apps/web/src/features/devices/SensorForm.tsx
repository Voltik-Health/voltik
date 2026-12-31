import type { Device, DeviceCreate } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { TextField } from '../../components/ui/Field';
import { useForm } from '../../components/ui/useForm';
import { dayOf, instantOf } from '../../lib/dates';
import { useNow } from '../../lib/useNow';
import { useCopy } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { DEVICES } from './paths';

const pt = {
  about: 'A Voltik recebe os valores de uma app no telemóvel que lê o sensor por Bluetooth, como o Juggluco ou o xDrip+.',
  tests: 'Estas apps não são dispositivos médicos certificados. Use-as só para testes, nunca para decidir o tratamento.',
  model: 'Marca e modelo do sensor',
  modelHint: 'Por exemplo, FreeStyle Libre 3 ou Dexcom ONE+.',
  noModel: 'Escreva a marca e o modelo.',
  ends: 'Quando tem de o trocar? (opcional)',
  past: 'Esta data já passou.',
  save: 'Ligar sensor',
  wrong: 'Este valor não foi aceite.',
};
const en: typeof pt = {
  about: 'Voltik gets the readings from an app on the phone that reads the sensor over Bluetooth, such as Juggluco or xDrip+.',
  tests: 'These apps are not certified medical devices. Use them for testing only, never to decide treatment.',
  model: 'Brand and model of the sensor',
  modelHint: 'For example, FreeStyle Libre 3 or Dexcom ONE+.',
  noModel: 'Enter the brand and the model.',
  ends: 'When do you have to change it? (optional)',
  past: 'This date has passed.',
  save: 'Connect sensor',
  wrong: 'This value was not accepted.',
};

/** Which sensor it is. The one in use, if there is one, keeps its readings and stops being read. */
export function SensorForm({ old, onDone }: { old: Device | null; onDone: (sensor: Device) => void }) {
  const t = useCopy({ pt, en });
  const today = dayOf(useNow());
  const send = useSend<Device>(['/v1/me']);
  const { ref, field, onSubmit, showServerErrors } = useForm({ brand_model: '', sensor_expires_at: '' }, (v) => ({
    brand_model: v.brand_model.trim() ? undefined : t.noModel,
    sensor_expires_at: v.sensor_expires_at && v.sensor_expires_at < today ? t.past : undefined,
  }));

  return (
    <form
      ref={ref}
      className="form"
      noValidate
      onSubmit={onSubmit((v) => {
        const body: DeviceCreate = { device_type: 'cgm_sensor', brand_model: v.brand_model.trim() };
        if (v.sensor_expires_at) body.sensor_expires_at = instantOf(v.sensor_expires_at, '23:59').toISOString();
        send.mutate(
          { method: 'POST', path: old ? `${DEVICES}/${old.id}/replace` : DEVICES, body },
          { onSuccess: onDone, onError: (error) => showServerErrors(error, t.wrong) },
        );
      })}
    >
      <p>{t.about}</p>
      <p>
        <strong>{t.tests}</strong>
      </p>
      <TextField label={t.model} hint={t.modelHint} maxLength={100} autoComplete="off" {...field('brand_model')} />
      <TextField label={t.ends} type="date" min={today} {...field('sensor_expires_at')} />
      <FormError error={send.error} />
      <Button type="submit" large busy={send.isPending}>
        {t.save}
      </Button>
    </form>
  );
}
