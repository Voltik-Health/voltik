// Illustrative afternoon for the landing hero. Not a real person's data:
// the card says "Exemplo ilustrativo" next to the chart.
//
// Shape: a post-lunch rise that starts to fall; at 15:00 ("agora") the
// forecast says it will cross the 70 mg/dL low threshold at about 15:25.

export type Reading = { minute: number; value: number };

/** Minutes after 13:30, every 5 min, up to "now" (15:00 = minute 90). */
export const measured: Reading[] = [
  148, 156, 163, 167, 168, 166, 161, 155, 149, 143, 137, 131, 126, 121, 117, 113, 110, 107, 104,
].map((value, i) => ({ minute: i * 5, value }));

/** Forecast from "now" to +30 min. Starts on the last measured reading. */
export const forecast: Reading[] = [104, 97, 90, 83, 76, 70, 65].map((value, i) => ({
  minute: 90 + i * 5,
  value,
}));

export const NOW_MINUTE = 90;
export const START_HOUR = 13;
export const START_MINUTE = 30;
export const LOW_THRESHOLD = 70;
export const HIGH_THRESHOLD = 180;

/** "13:30" + minutes -> "HH:MM" */
export function clock(minute: number): string {
  const total = START_HOUR * 60 + START_MINUTE + minute;
  const h = Math.floor(total / 60);
  const m = total % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

/** First forecast point at or below the low threshold. */
export const lowCrossing = forecast.find((r) => r.value <= LOW_THRESHOLD);

export const current = measured[measured.length - 1]!;
export const in30 = forecast[forecast.length - 1]!;
