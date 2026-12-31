import type { Food, FoodServing } from '../../api/types';
import type { Locale } from '../i18n/locale';
import { num } from '../../lib/numbers';

/** A food on the plate. The quantity is in servings, as the API wants it. */
export type Portion = { food: Food; serving: FoodServing; quantity: number };

const WEIGHT = /^(\d+) (g|ml)$/; // '100 g'
const ONE = /^1 (\p{L}+)$/u; // '1 prato', but not '1 colher de sopa'

/**
 * How a serving is counted. '100 g' is only a weight, so the person says the grams
 * (`size` of them make one serving). '1 prato' is counted by halves.
 */
export function measureOf(description: string) {
  const weight = WEIGHT.exec(description);
  return weight ? { byWeight: true, size: Number(weight[1]), unit: weight[2]!, step: 10 } : { byWeight: false, size: 1, unit: description, step: 0.5 };
}

/** What goes after the number: '150' g, '1,5' pratos, '2' × 1 colher de sopa. */
export function unitText(quantity: number, description: string): string {
  const { byWeight, unit } = measureOf(description);
  if (byWeight) return unit;
  const word = ONE.exec(description)?.[1];
  if (!word) return `× ${description}`;
  return quantity > 1 && !word.endsWith('s') ? `${word}s` : word;
}

/** '150 g', '1 prato', '1,5 pratos'. */
export function amountText(quantity: number, description: string, locale: Locale): string {
  const { byWeight, size } = measureOf(description);
  return !byWeight && quantity === 1 ? description : `${num(quantity * size, locale, 2)} ${unitText(quantity, description)}`;
}

/** One serving, of a kind people use at a table ('1 prato') before one that is only a weight. */
export function portionOf(food: Food): Portion {
  const serving = food.servings.find((s) => !measureOf(s.serving_description).byWeight) ?? food.servings[0]!;
  return { food, serving, quantity: 1 };
}

/** What the API takes: two decimals, from 0.01 to 100 servings. */
export const roundQuantity = (quantity: number): number => Math.min(100, Math.max(0.01, Math.round(quantity * 100) / 100));

export const carbsOf = ({ serving, quantity }: Portion): number => serving.carbs_g * quantity;

export const totalOf = (plate: Portion[]): number => plate.reduce((sum, portion) => sum + carbsOf(portion), 0);

/** Puts a food on the plate. One that is already there gets one more serving. */
export function addTo(plate: Portion[], food: Food): Portion[] {
  if (!plate.some((p) => p.food.id === food.id)) return [...plate, portionOf(food)];
  return plate.map((p) => (p.food.id === food.id ? { ...p, quantity: roundQuantity(p.quantity + 1) } : p));
}
