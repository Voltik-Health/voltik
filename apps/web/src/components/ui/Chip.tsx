import type { ReactNode } from 'react';

export type Tone = 'ok' | 'high' | 'low' | 'stale' | 'info';

/** A state in one or two words. The words say it; the colour only helps. */
export function Chip({ tone, icon, children }: { tone: Tone; icon?: ReactNode; children: ReactNode }) {
  return (
    <span className={`chip chip--${tone}`}>
      {icon}
      {children}
    </span>
  );
}
