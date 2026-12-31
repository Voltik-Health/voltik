import { describe, expect, test } from 'vitest';

import type { Food, FoodServing, GlucoseReading, InsulinLog, Meal } from '../../api/types';
import { closeDose, isDose, isUnusual, largestDose } from './doses';
import { entriesOf, mealAt } from './entries';
import { addTo, amountText, carbsOf, measureOf, portionOf, roundQuantity, totalOf } from './portions';
import { activityText } from './texts';

const dose = (dose_units: number, at: string, insulin_type: InsulinLog['insulin_type'] = 'rapid_bolus') => ({ id: at, dose_units, insulin_type, administered_at: at }) as InsulinLog;
const serving = (serving_description: string, carbs_g: number) => ({ id: serving_description, serving_description, carbs_g }) as FoodServing;
const food = (id: string, ...servings: FoodServing[]) => ({ id, food_name: id, servings }) as Food;

describe('a dose', () => {
  test('goes from half a unit to 100, in half units', () => {
    expect([0.5, 6, 7.5, 100].every(isDose)).toBe(true);
    expect([null, 0, 0.3, 6.2, 100.5, -2].some(isDose)).toBe(false);
  });

  test('is asked about when it is large, or twice what the person ever logged', () => {
    const logs = [dose(6, '2026-12-28T12:00:00Z'), dose(18, '2026-12-28T22:00:00Z', 'basal')];
    expect(largestDose(logs, 'rapid_bolus')).toBe(6);
    expect(isUnusual(11.5, 6)).toBe(false);
    expect(isUnusual(12, 6)).toBe(true);
    expect(isUnusual(30.5, 28)).toBe(true);
    expect(isUnusual(20, 0)).toBe(false); // nothing logged yet: nothing to compare with
  });

  test('of the same insulin in the last three hours is remembered', () => {
    const logs = [dose(6, '2026-12-28T12:00:00Z'), dose(18, '2026-12-28T13:00:00Z', 'basal')];
    expect(closeDose(logs, 'rapid_bolus', Date.parse('2026-12-28T14:59:00Z'))?.dose_units).toBe(6);
    expect(closeDose(logs, 'rapid_bolus', Date.parse('2026-12-28T15:00:00Z'))).toBeNull();
  });
});

describe('a portion', () => {
  const rice = food('Arroz', serving('100 g', 28));
  const soup = food('Sopa', serving('100 g', 5), serving('1 prato', 15));

  test('of something sold by weight is in grams', () => {
    expect(measureOf('100 g')).toMatchObject({ byWeight: true, size: 100, unit: 'g' });
    expect(amountText(1.5, '100 g', 'pt')).toBe('150 g');
    expect(carbsOf({ ...portionOf(rice), quantity: 1.5 })).toBe(42);
  });

  test('of a dish is in plates, also when it can be weighed', () => {
    expect(portionOf(soup)).toMatchObject({ quantity: 1, serving: { serving_description: '1 prato' } });
    expect([0.5, 1, 1.5].map((n) => amountText(n, '1 prato', 'pt'))).toEqual(['0,5 prato', '1 prato', '1,5 pratos']);
    expect(amountText(2, '1 colher de sopa', 'pt')).toBe('2 × 1 colher de sopa');
  });

  test('counts once more when the same food is picked again', () => {
    const plate = addTo(addTo(addTo([], soup), rice), soup);
    expect(plate.map((p) => p.quantity)).toEqual([2, 1]);
    expect(totalOf(plate)).toBe(58);
  });

  test('never leaves what the API takes', () => {
    expect([0, 0.333, 250].map(roundQuantity)).toEqual([0.01, 0.33, 100]);
  });
});

test('the day keeps apart what was eaten and what is planned', () => {
  const meals = [
    { id: 'a', status: 'eaten', eaten_at: '2026-12-29T08:05:00Z', meal_type: 'breakfast' },
    { id: 'b', status: 'planned', planned_time: null, meal_type: 'dinner' },
    { id: 'c', status: 'planned', planned_time: '16:30', meal_type: 'afternoon_snack' },
    { id: 'd', status: 'cancelled', meal_type: 'lunch' },
  ] as Partial<Meal>[] as Meal[];
  const readings = [
    { id: 1, source: 'cgm_sensor', measured_at: '2026-12-29T09:00:00Z' },
    { id: 2, source: 'manual_fingerstick', measured_at: '2026-12-29T09:30:00Z' },
  ] as Partial<GlucoseReading>[] as GlucoseReading[];
  const { done, planned } = entriesOf({ meals, insulin: [], activities: [], readings });
  expect(done.map((e) => [e.clock, e.kind])).toEqual([['09:30', 'prick'], ['08:05', 'meal']]);
  expect(planned.map((e) => [e.clock, e.id])).toEqual([['16:30', 'c'], ['20:00', 'b']]);
});

test('guesses the meal by the hour', () => {
  expect(['07:40', '12:50', '16:20', '20:00', '02:00'].map(mealAt)).toEqual(['breakfast', 'lunch', 'afternoon_snack', 'dinner', 'other']);
});

test('an activity of the app follows the language, and any other keeps its words', () => {
  expect(activityText('Caminhar', 'en')).toBe('Walking');
  expect(activityText('Walking', 'pt')).toBe('Caminhar');
  expect(activityText('Dança', 'en')).toBe('Dança');
});
