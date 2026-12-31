import type { Activity, InsulinLog, Meal } from '../../api/types';

/** The day in figures. Only what was eaten counts; what is planned is apart. */
export function sumOf(meals: Meal[], insulin: InsulinLog[], activities: Activity[]) {
  const carbs = (status: Meal['status']) => meals.filter((m) => m.status === status).reduce((sum, m) => sum + m.total_carbs_g, 0);
  const units = (test: (log: InsulinLog) => boolean) => insulin.filter(test).reduce((sum, log) => sum + log.dose_units, 0);
  return {
    carbs: carbs('eaten'),
    planned: carbs('planned'),
    rapid: units((log) => log.insulin_type !== 'basal'),
    basal: units((log) => log.insulin_type === 'basal'),
    minutes: activities.reduce((sum, a) => sum + a.duration_minutes, 0),
  };
}
