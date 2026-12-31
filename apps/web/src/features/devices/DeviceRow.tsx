import { useState } from 'react';

import type { Device } from '../../api/types';
import { DropIcon, WatchIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { Chip } from '../../components/ui/Chip';
import { agoText, HOUR } from '../../lib/dates';
import { useCopy, useLocale } from '../i18n/useLocale';
import { RemoveDialog } from './RemoveDialog';
import { deviceTexts } from './texts';

const pt = {
  connected: 'Ligado',
  quiet: 'Sem dados recentes',
  battery: (percent: number) => `bateria ${percent} %`,
  sent: (when: string) => `Último envio ${when}`,
  remove: 'Desligar',
};
const en: typeof pt = {
  connected: 'Connected',
  quiet: 'No recent data',
  battery: (percent) => `battery ${percent}%`,
  sent: (when) => `Last sent ${when}`,
  remove: 'Disconnect',
};

/** The API keeps a watch as active even inside a drawer: only recent data says that it is working. */
const RECENT = 3 * HOUR;

/** A watch, a band or a finger-prick meter. */
export function DeviceRow({ device, now }: { device: Device; now: number }) {
  const t = useCopy({ pt, en });
  const { types } = useCopy(deviceTexts);
  const locale = useLocale();
  const [asking, setAsking] = useState(false);
  const { brand_model: name, device_type: type, battery_percent: battery, last_synced_at: sent } = device;
  const recent = device.connection_status === 'active' && sent !== null && now - Date.parse(sent) < RECENT;
  return (
    <li className="row">
      <span className="badge">{type === 'glucometer' ? <DropIcon /> : <WatchIcon />}</span>
      <span className="row__text">
        <strong>{name}</strong>
        <span>{battery === null ? types[type] : `${types[type]}, ${t.battery(battery)}`}</span>
        {sent && <span>{t.sent(agoText(sent, now, locale))}</span>}
      </span>
      {type !== 'glucometer' && <Chip tone={recent ? 'ok' : 'stale'}>{recent ? t.connected : t.quiet}</Chip>}
      <Button look="quiet" onClick={() => setAsking(true)}>
        {t.remove} <span className="sr-only">{name}</span>
      </Button>
      {asking && <RemoveDialog device={device} onClose={() => setAsking(false)} />}
    </li>
  );
}
