import { useState } from 'react';

import type { Device } from '../../api/types';
import { Dialog } from '../../components/ui/Dialog';
import { useCopy } from '../i18n/useLocale';
import { PhoneApp } from './PhoneApp';
import { SensorForm } from './SensorForm';

const pt = { connect: 'Ligar um sensor verdadeiro', change: 'Trocar de sensor', app: 'Ligar a app do telemóvel' };
const en: typeof pt = { connect: 'Connect a real sensor', change: 'Change the sensor', app: 'Connect the app on the phone' };

type Props = {
  /** The sensor in use, if there is one: the new one takes its place. */
  old: Device | null;
  /** A sensor already in Voltik, of which only the app on the phone is missing. */
  sensor?: Device;
  onClose: () => void;
};

/** Connects a real sensor: first which one it is, then the app on the phone that reads it. */
export function ConnectDialog({ old, sensor, onClose }: Props) {
  const t = useCopy({ pt, en });
  const [connected, setConnected] = useState(sensor);
  return (
    <Dialog title={connected ? t.app : old ? t.change : t.connect} onClose={onClose}>
      {connected ? <PhoneApp sensor={connected} /> : <SensorForm old={old} onDone={setConnected} />}
    </Dialog>
  );
}
