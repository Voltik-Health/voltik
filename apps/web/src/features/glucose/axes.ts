// What every chart of the glucose has in common.
import type { GlucoseLimits } from '../../api/types';

export const axis = { stroke: 'var(--v-border-strong)', tick: { fill: 'var(--v-text-muted)', fontSize: 14 }, tickLine: false, axisLine: false };

/** From 40 up to at least the person's very high limit, so that a calm day looks calm and two days can be compared. */
export function valueAxis(limits: GlucoseLimits, lowest: number, highest: number) {
  const top = Math.max(limits.critical_high_mg_dl, Math.ceil((highest + 10) / 50) * 50);
  return { ...axis, width: 42, domain: [Math.min(40, lowest), top], ticks: [limits.target_min_mg_dl, limits.target_max_mg_dl, top] };
}
