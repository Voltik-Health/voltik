import type { GlucoseTrend } from '../../api/types';
import { ArrowRightIcon } from '../../components/icons';
import type { GlucoseState } from '../../lib/glucose';
import { useCopy } from '../i18n/useLocale';
import { glucoseTexts } from './texts';
import './glucose.css';

type Props = { value: number | null; state: GlucoseState; trend?: GlucoseTrend };

/**
 * The value inside the ring of the app. The ring does not measure anything: its
 * colour says the state, and the words beside it say the same.
 */
export function GlucoseRing({ value, state, trend = 'unknown' }: Props) {
  const t = useCopy(glucoseTexts);
  const direction = state === 'stale' ? '' : t.trends[trend];
  return (
    <div className={`ring ring--${state}`}>
      <svg viewBox="0 0 200 200" aria-hidden>
        <defs>
          <linearGradient id="ring-brand" x1="0" y1="1" x2="1" y2="0">
            <stop offset="0%" stopColor="var(--v-brand-aqua)" />
            <stop offset="100%" stopColor="var(--v-brand-sky)" />
          </linearGradient>
        </defs>
        {/* pathLength makes the whole circle measure 100, so 86 is 86 % of it (glucose.css). */}
        <circle className="ring__track" cx="100" cy="100" r="90" />
        <circle className="ring__arc" cx="100" cy="100" r="90" pathLength={100} />
      </svg>
      <p className="ring__in">
        <span>mg/dL</span>
        <strong>{value ?? '--'}</strong>
        <span className="ring__trend">
          {direction && <ArrowRightIcon className={`trend trend--${trend}`} />}
          {direction || (value === null ? t.noReadings : '')}
        </span>
      </p>
    </div>
  );
}
