import { useId, type CSSProperties, type ReactNode } from 'react';

import { useLocale } from '../i18n/useLocale';
import type { Consultation } from './api';
import { closeness } from './closeness';
import { clockText, leftText } from './lisbon';
import { Initials } from './shared';
import { useNow } from './useNow';

type RingProps = { value: number; size?: 'sm'; live?: boolean; children?: ReactNode };

/** The ring of the app's home, here for the way to a consultation. Decorative: the text beside it says the same. */
export function Ring({ value, size, live, children }: RingProps) {
  const id = useId();
  return (
    <div className={`tele__ring${size ? ' tele__ring--sm' : ''}${live ? ' tele__ring--live' : ''}`} aria-hidden>
      <svg viewBox="0 0 200 200">
        <defs>
          <linearGradient id={id} x1="0" y1="0" x2="1" y2="1">
            <stop stopColor="var(--v-brand-aqua)" />
            <stop offset="1" stopColor="var(--v-brand-sky)" />
          </linearGradient>
        </defs>
        <circle className="tele__ring-track" cx="100" cy="100" r="90" />
        <circle className="tele__ring-arc" cx="100" cy="100" r="90" pathLength={100} stroke={`url(#${id})`} style={{ '--value': value * 100 } as CSSProperties} />
      </svg>
      <div className="tele__ring-in">{children}</div>
    </div>
  );
}

/** What is left until the consultation; once the room is open, who is on the other side. */
export function Countdown({ visit: c, who }: { visit: Consultation; who: string }) {
  const locale = useLocale();
  const now = useNow(c.join_url ? 1000 : 15_000);
  const left = Date.parse(c.scheduled_at) - now;
  const { number, unit } = leftText(c.scheduled_at, now, locale);
  return (
    <Ring value={c.join_url ? 1 : closeness(c, now)} live={!!c.join_url}>
      {c.join_url ? (
        <>
          <span className="tele__ring-who">
            <Initials name={who} />
          </span>
          {left > 0 && <span className="tele__ring-clock">{clockText(left)}</span>}
        </>
      ) : (
        <>
          <strong>{number}</strong>
          <span>{unit}</span>
        </>
      )}
    </Ring>
  );
}
