import type { ActivityIntensity, InsulinType, MealType } from '../../api/types';

export const mealNames = {
  pt: { breakfast: 'Pequeno-almoço', morning_snack: 'Lanche da manhã', lunch: 'Almoço', afternoon_snack: 'Lanche', dinner: 'Jantar', evening_snack: 'Ceia', other: 'Outra refeição' } satisfies Record<MealType, string>,
  en: { breakfast: 'Breakfast', morning_snack: 'Morning snack', lunch: 'Lunch', afternoon_snack: 'Afternoon snack', dinner: 'Dinner', evening_snack: 'Evening snack', other: 'Other meal' } satisfies Record<MealType, string>,
};

export const insulinNames = {
  pt: { rapid_bolus: 'Insulina rápida', ultra_rapid_bolus: 'Insulina ultrarrápida', basal: 'Insulina lenta', premixed: 'Insulina pré-misturada' } satisfies Record<InsulinType, string>,
  en: { rapid_bolus: 'Rapid insulin', ultra_rapid_bolus: 'Ultra-rapid insulin', basal: 'Long-acting insulin', premixed: 'Premixed insulin' } satisfies Record<InsulinType, string>,
};

export const intensityNames = {
  pt: { light: 'Leve', moderate: 'Moderado', vigorous: 'Intenso' } satisfies Record<ActivityIntensity, string>,
  en: { light: 'Light', moderate: 'Moderate', vigorous: 'Vigorous' } satisfies Record<ActivityIntensity, string>,
};
