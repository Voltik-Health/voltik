import type { Activity, GlucoseReading, InsulinLog, Meal, MealType } from '../../api/types';
import { clockOf } from '../../lib/dates';

/** One line of the day, whatever it is. `at` is empty in a meal that is only planned. */
export type Entry = { id: string; at: string; clock: string } & (
  | { kind: 'meal'; meal: Meal }
  | { kind: 'insulin'; log: InsulinLog }
  | { kind: 'activity'; activity: Activity }
  | { kind: 'prick'; reading: GlucoseReading }
);

/** The usual hour of each meal, for one that is planned without an hour. */
export const USUAL_TIME: Record<MealType, string> = {
  breakfast: '08:00', morning_snack: '10:30', lunch: '13:00', afternoon_snack: '16:00', dinner: '20:00', evening_snack: '22:30', other: '11:00',
};

/** Which meal it probably is at this hour. The person can change it. */
export function mealAt(clock: string): MealType {
  if (clock >= '05:00' && clock < '11:00') return 'breakfast';
  if (clock >= '11:00' && clock < '15:15') return 'lunch';
  if (clock >= '15:15' && clock < '18:30') return 'afternoon_snack';
  if (clock >= '18:30' && clock < '23:00') return 'dinner';
  return 'other';
}

export type Records = { meals: Meal[]; insulin: InsulinLog[]; activities: Activity[]; readings: GlucoseReading[] };

/** The records in order: what happened, the newest first, and what is still only planned, the next one first. */
export function entriesOf({ meals, insulin, activities, readings }: Records): { done: Entry[]; planned: Entry[] } {
  const when = (at: string) => ({ at, clock: clockOf(at) });
  const done: Entry[] = [
    ...meals.filter((m) => m.status === 'eaten').map((meal) => ({ kind: 'meal' as const, id: meal.id, ...when(meal.eaten_at!), meal })),
    ...insulin.map((log) => ({ kind: 'insulin' as const, id: log.id, ...when(log.administered_at), log })),
    ...activities.map((activity) => ({ kind: 'activity' as const, id: activity.id, ...when(activity.started_at), activity })),
    ...readings
      .filter((r) => r.source === 'manual_fingerstick')
      .map((reading) => ({ kind: 'prick' as const, id: String(reading.id), ...when(reading.measured_at), reading })),
  ];
  const planned: Entry[] = meals
    .filter((m) => m.status === 'planned')
    .map((meal) => ({ kind: 'meal' as const, id: meal.id, at: '', clock: meal.planned_time ?? USUAL_TIME[meal.meal_type], meal }));
  return {
    done: done.toSorted((a, b) => Date.parse(b.at) - Date.parse(a.at)),
    planned: planned.toSorted((a, b) => a.clock.localeCompare(b.clock)),
  };
}

/** Where the API keeps each kind of record. */
export const PATHS: Record<Entry['kind'], string> = {
  meal: '/v1/me/meals',
  insulin: '/v1/me/insulin-logs',
  activity: '/v1/me/activities',
  prick: '/v1/me/glucose-readings',
};

/** What changes on other pages when something is logged or deleted. */
export const CHANGES: Record<Entry['kind'], string[]> = {
  meal: [PATHS.meal],
  insulin: [PATHS.insulin],
  activity: [PATHS.activity],
  // A value also changes the alerts, the forecast and the time in range.
  prick: [PATHS.prick, '/v1/me/alerts', '/v1/me/predictions', '/v1/me/stats'],
};
