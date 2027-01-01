import type { ReactNode } from 'react';

import type { Alert } from '../../api/types';
import { BellIcon, SensorIcon, TrendDownIcon, WarningIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { whenText } from '../../lib/dates';
import { alertName, glucoseTexts } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useMe } from '../session/sessionContext';
import { canConfirm } from './canConfirm';
import { useAcknowledge } from './useAcknowledge';

const pt = {
  acknowledge: 'Já vi',
  pending: 'Por ver',
  seenBy: (name: string) => `Visto por ${name}`,
  seen: 'Visto',
};
const en: typeof pt = {
  acknowledge: 'Got it',
  pending: 'Not seen yet',
  seenBy: (name) => `Seen by ${name}`,
  seen: 'Seen',
};

const icons: Record<Alert['alert_type'], ReactNode> = {
  predicted_low: <TrendDownIcon />,
  predicted_high: <TrendDownIcon className="flip" />,
  critical_low: <WarningIcon />,
  critical_high: <WarningIcon />,
  sensor_disconnected: <SensorIcon />,
  sensor_expiring: <SensorIcon />,
};

const lowerFirst = (text: string) => text.charAt(0).toLowerCase() + text.slice(1);

export type AlertItem = { alert: Alert; /** Whose it is, when the list is of several people. */ who?: string };

export function AlertList({ items }: { items: AlertItem[] }) {
  const t = useCopy({ pt, en });
  const me = useMe();
  const texts = useCopy(glucoseTexts);
  const locale = useLocale();
  const { acknowledge, busy } = useAcknowledge();
  return (
    <ul className="rows">
      {items.map(({ alert, who }) => (
        <li key={alert.id} className="row">
          <span className="badge">{icons[alert.alert_type] ?? <BellIcon />}</span>
          <span className="row__text">
            <strong>{who ? `${who}: ${lowerFirst(alertName(texts, alert))}` : alertName(texts, alert)}</strong>
            <span>
              {whenText(alert.triggered_at, locale)}
              {alert.source_value_mg_dl !== null && ` · ${alert.source_value_mg_dl} mg/dL`}
            </span>
            {alert.ack_status === 'pending' ? (
              <span>{t.pending}</span>
            ) : (
              <span>{alert.acknowledged_by ? t.seenBy(alert.acknowledged_by.full_name) : t.seen}</span>
            )}
          </span>
          {canConfirm(alert, me.id) && (
            <Button look="soft" busy={busy} onClick={() => acknowledge(alert)}>
              {t.acknowledge}
              <span className="sr-only">
                : {alertName(texts, alert)} {who}
              </span>
            </Button>
          )}
        </li>
      ))}
    </ul>
  );
}
