import type { Food, FoodServing } from '../api/types';
import { idOf } from './random';

// A small part of a food catalogue. The values are approximate, for the demo only.
// [name, serving, grams of the serving or null, carbohydrates, calories]
const LIST: [string, string, number | null, number, number][] = [
  ['Arroz branco cozido', '100 g', 100, 28, 128], ['Arroz de pato', '1 prato', null, 65, 640], ['Aveia, flocos', '100 g', 100, 58, 372],
  ['Bacalhau à Brás', '1 prato', null, 38, 520], ['Bacalhau com natas', '1 prato', null, 42, 690], ['Banana', '1 unidade', null, 25, 105],
  ['Batata cozida', '100 g', 100, 18.5, 87], ['Batata frita', '100 g', 100, 34, 290], ['Bitoque com batata frita', '1 prato', null, 62, 820],
  ['Café com leite', '1 copo', null, 12, 95], ['Caldo verde', '1 taça', null, 16, 150], ['Cozido à portuguesa', '1 prato', null, 48, 780],
  ['Esparguete cozido', '100 g', 100, 25, 131], ['Feijão cozido', '100 g', 100, 14, 103], ['Francesinha', '1 prato', null, 70, 1150],
  ['Frango grelhado', '100 g', 100, 0, 165], ['Iogurte natural', '1 unidade', null, 7, 76], ['Laranja', '1 unidade', null, 14, 62],
  ['Leite meio gordo', '1 copo', null, 12, 118], ['Maçã', '1 unidade', null, 15, 72], ['Massa à bolonhesa', '1 prato', null, 72, 610],
  ['Mel', '1 colher de sopa', null, 17, 64], ['Pão com fiambre', '1 unidade', null, 30, 210], ['Pão de mistura', '1 unidade', null, 28, 145],
  ['Pastel de nata', '1 unidade', null, 24, 298], ['Pescada cozida', '100 g', 100, 0, 90], ['Pera', '1 unidade', null, 17, 80],
  ['Queijo fresco', '1 unidade', null, 2, 110], ['Salada mista', '1 prato', null, 8, 60], ['Sopa de legumes', '1 taça', null, 14, 95],
  ['Sumo de laranja', '1 copo', null, 22, 94], ['Tostas integrais', '1 unidade', null, 9, 48], ['Uvas', '100 g', 100, 17, 70],
];

export const FOODS: readonly Food[] = LIST.map(([name, description, grams, carbs, calories]) => {
  const id = idOf(`food ${name}`);
  const serving: FoodServing = {
    id: idOf(`serving ${name}`), serving_description: description, metric_amount: grams, metric_unit: grams === null ? null : 'g',
    carbs_g: carbs, calories_kcal: calories, protein_g: 0, fat_g: 0, fiber_g: null, sugars_g: null, saturated_fat_g: null, sodium_mg: null,
  };
  return {
    id, food_name: name, brand: null, food_type: 'generic', data_source: 'portuguese_traditional', category: null, barcode_ean: null, is_verified: true, is_own: false,
    source_attribution: null, servings: [serving], components: [], created_at: '2026-10-01T09:00:00Z', updated_at: '2026-10-01T09:00:00Z',
  };
});

const plain = (text: string) => text.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();

/** Ignores accents and case, as the API does: 'pao' finds 'Pão'. */
export const searchFoods = (q: string, limit: number): Food[] => FOODS.filter((f) => plain(f.food_name).includes(plain(q))).slice(0, limit);

export function servingOf(id: string): { food: Food; serving: FoodServing } | undefined {
  for (const food of FOODS) for (const serving of food.servings) if (serving.id === id) return { food, serving };
  return undefined;
}

export const foodNamed = (name: string): { food: Food; serving: FoodServing } => {
  const food = FOODS.find((f) => f.food_name === name)!;
  return { food, serving: food.servings[0]! };
};
