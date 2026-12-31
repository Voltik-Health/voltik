import type { Device } from '../../api/types';
import { SIMULATOR } from '../../lib/glucose';

const pt = {
  types: {
    cgm_sensor: 'Sensor de glicemia', smartwatch: 'Relógio', smartband: 'Pulseira', glucometer: 'Medidor de picada',
  } satisfies Record<Device['device_type'], string>,
  simulated: 'Sensor simulado',
  /** How long until the sensor has to be changed. */
  change: (days: number) =>
    days < 0 ? 'Já passou a data de o trocar' : days === 0 ? 'Trocar hoje' : days === 1 ? 'Trocar amanhã' : `Faltam ${days} dias para o trocar`,
};

const en: typeof pt = {
  types: { cgm_sensor: 'Glucose sensor', smartwatch: 'Watch', smartband: 'Band', glucometer: 'Finger-prick meter' },
  simulated: 'Simulated sensor',
  change: (days) => (days < 0 ? 'Its change date has passed' : days === 0 ? 'Change it today' : days === 1 ? 'Change it tomorrow' : `${days} days until you change it`),
};

export const deviceTexts = { pt, en };

export const deviceName = (device: Device, texts: typeof pt) => (device.brand_model === SIMULATOR ? texts.simulated : device.brand_model);
