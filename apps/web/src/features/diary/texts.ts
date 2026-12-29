import type { ActivityIntensity, InsulinType, MealType } from '../../api/types';
import type { Locale } from '../i18n/locale';

export const mealNames = {
  pt: { breakfast: 'Pequeno-almoço', morning_snack: 'Lanche da manhã', lunch: 'Almoço', afternoon_snack: 'Lanche', dinner: 'Jantar', evening_snack: 'Ceia', other: 'Outra refeição' } satisfies Record<MealType, string>,
  en: { breakfast: 'Breakfast', morning_snack: 'Morning snack', lunch: 'Lunch', afternoon_snack: 'Afternoon snack', dinner: 'Dinner', evening_snack: 'Evening snack', other: 'Other meal' } satisfies Record<MealType, string>,
};

export const insulinNames = {
  pt: { rapid_bolus: 'Insulina rápida', ultra_rapid_bolus: 'Insulina ultrarrápida', basal: 'Insulina lenta', premixed: 'Insulina pré-misturada' } satisfies Record<InsulinType, string>,
  en: { rapid_bolus: 'Rapid insulin', ultra_rapid_bolus: 'Ultra-rapid insulin', basal: 'Long-acting insulin', premixed: 'Premixed insulin' } satisfies Record<InsulinType, string>,
};

export const intensityNames = {
  pt: { light: 'Leve', moderate: 'Médio', vigorous: 'Forte' } satisfies Record<ActivityIntensity, string>,
  en: { light: 'Light', moderate: 'Medium', vigorous: 'Hard' } satisfies Record<ActivityIntensity, string>,
};

/** What the app offers to pick. The API keeps the words, in the language they were chosen in. */
export const ACTIVITIES = {
  pt: ['Caminhar', 'Correr', 'Bicicleta', 'Ginásio', 'Trabalho físico', 'Jardim', 'Outra'],
  en: ['Walking', 'Running', 'Cycling', 'Gym', 'Physical work', 'Gardening', 'Other'],
};

/** An activity in the language of the page, if it is one of those of the app; any other keeps its own words. */
export function activityText(name: string, locale: Locale): string {
  const at = [ACTIVITIES.pt, ACTIVITIES.en].map((list) => list.indexOf(name)).find((i) => i >= 0);
  return at === undefined ? name : ACTIVITIES[locale][at]!;
}
