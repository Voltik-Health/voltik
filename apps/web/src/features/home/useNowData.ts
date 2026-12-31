import type { AlertPage, GlucosePrediction, GlucoseReading, GlucoseReadingPage, Patient } from '../../api/types';
import { HOUR } from '../../lib/dates';
import { currentForecast, heldPrick, mostUrgent, stateOf } from '../../lib/glucose';
import { useNow } from '../../lib/useNow';
import { query } from '../../api/client';
import { LIVE, useGet } from '../portal/data';

/** The readings of the last hours. The address only changes at each full hour, so every minute it is the same request again. */
export function useRecentReadings(hours: number, now: number) {
  const hour = Math.floor(now / HOUR) * HOUR;
  const range = query({ from: new Date(hour - hours * HOUR).toISOString(), to: new Date(hour + HOUR).toISOString() });
  return useGet<GlucoseReadingPage>(`/v1/me/glucose-readings${range}`, { every: LIVE, keep: true });
}

/**
 * What the home says at this moment. It asks again every minute, and the clock runs
 * by itself: if the answers stop coming, the value on the screen turns "out of date".
 */
export function useNowData(limits: Patient) {
  const now = useNow();
  const latest = useGet<GlucoseReading | null>('/v1/me/glucose-readings/latest', { every: LIVE });
  const recent = useRecentReadings(3, now);
  const forecast = useGet<GlucosePrediction | null>('/v1/me/predictions/latest', { every: LIVE });
  const alerts = useGet<AlertPage>('/v1/me/alerts?ack_status=pending', { every: LIVE });

  const last = latest.data ?? null;
  // A low or very high finger-prick rules the screen until another one is made (lib/glucose.ts).
  const held = heldPrick([...(recent.data?.items ?? []), ...(last ? [last] : [])], limits, now);
  const shown = held && stateOf(held, limits, now) !== 'stale' ? held : last;
  const state = stateOf(shown, limits, now);
  return {
    now,
    latest,
    held,
    shown,
    state,
    forecast: held || state === 'stale' ? null : currentForecast(forecast.data, last, limits, now),
    alert: mostUrgent(alerts.data?.items ?? [], now),
  };
}
