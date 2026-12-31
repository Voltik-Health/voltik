import type { ReactNode } from 'react';

import { CheckIcon, ClockIcon, InfoIcon, WarningIcon } from '../icons';

export type Tone = 'ok' | 'high' | 'low' | 'stale' | 'info';

const ICONS: Record<Tone, ReactNode> = { ok: <CheckIcon />, high: <WarningIcon />, low: <WarningIcon />, stale: <ClockIcon />, info: <InfoIcon /> };

/** A state in one or two words, with an icon. The words say it; the icon and the colour only help. */
export function Chip({ tone, icon = ICONS[tone], children }: { tone: Tone; icon?: ReactNode; children: ReactNode }) {
  return (
    <span className={`chip chip--${tone}`}>
      {icon}
      {children}
    </span>
  );
}
