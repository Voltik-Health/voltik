import type { ReactNode } from 'react';

import type { Alert } from '../../api/types';
import { BellIcon, SensorIcon, TrendDownIcon, WarningIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { whenText } from '../../lib/dates';
import { glucoseTexts } from '../glucose/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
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

export type AlertItem = { alert: Alert; /** Whose it is, when the list is of several people. */ who?: string };

/** `readOnly` is for a clinician, who sees the alerts but is not one of the people that Voltik warns. */
export function AlertList({ items, readOnly = false }: { items: AlertItem[]; readOnly?: boolean }) {
  const t = useCopy({ pt, en });
  const names = useCopy(glucoseTexts).alerts;
  const locale = useLocale();
  const { acknowledge, busy } = useAcknowledge();
  return (
    <ul className="rows">
      {items.map(({ alert, who }) => (
        <li key={alert.id} className="row">
          <span className="badge">{icons[alert.alert_type] ?? <BellIcon />}</span>
          <span className="row__text">
            <strong>{who ? `${who}: ${names[alert.alert_type].toLowerCase()}` : names[alert.alert_type]}</strong>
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
          {alert.ack_status === 'pending' && !readOnly && (
            <Button look="soft" busy={busy} onClick={() => acknowledge(alert)}>
              {t.acknowledge}
              <span className="sr-only">
                : {names[alert.alert_type]} {who}
              </span>
            </Button>
          )}
        </li>
      ))}
    </ul>
  );
}
