// Meals, insulin and activity. Every day of every person can be worked out, so
// the portal has a past to show whatever the day it is opened. What the person
// changes is in the database and wins over it.
import type { Activity, InsulinLog, InsulinType, Meal, MealItem, MealType } from '../api/types';
import { addDays, dayOf, instantOf, MINUTE } from '../lib/dates';
import type { Db, Owned } from './db';
import { foodNamed, servingOf } from './foods';
import type { Person } from './people';
import { chance, idOf, pick } from './random';

type Dish = [food: string, quantity: number];
type Slot = { type: MealType; clock: string; menus: readonly Dish[][] };

const SLOTS: readonly Slot[] = [
  { type: 'breakfast', clock: '07:40', menus: [[['Pão com fiambre', 1], ['Café com leite', 1]], [['Aveia, flocos', 0.5], ['Leite meio gordo', 1]], [['Pão de mistura', 1], ['Queijo fresco', 1], ['Laranja', 1]]] },
  { type: 'lunch', clock: '12:50', menus: [[['Sopa de legumes', 1], ['Arroz de pato', 1]], [['Bitoque com batata frita', 1]], [['Frango grelhado', 1.5], ['Arroz branco cozido', 1.5], ['Salada mista', 1]], [['Cozido à portuguesa', 1], ['Pera', 1]], [['Massa à bolonhesa', 1]]] },
  { type: 'afternoon_snack', clock: '16:20', menus: [[['Maçã', 1]], [['Iogurte natural', 1], ['Tostas integrais', 2]], [['Banana', 1]]] },
  { type: 'dinner', clock: '20:00', menus: [[['Caldo verde', 1], ['Bacalhau à Brás', 1]], [['Pescada cozida', 1.5], ['Batata cozida', 2]], [['Sopa de legumes', 1], ['Bacalhau com natas', 1]], [['Esparguete cozido', 2], ['Salada mista', 1]]] },
];

const minutesLater = (clock: string, minutes: number) => {
  const [h, m] = clock.split(':').map(Number);
  const total = h! * 60 + m! + minutes;
  return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
};

export function mealItem(serving_id: string, serving_quantity: number, is_eaten: boolean, id: string, created_at: string): MealItem | null {
  const found = servingOf(serving_id);
  if (!found) return null;
  const { food, serving } = found;
  return {
    id, food_id: food.id, food_name: food.food_name, serving_id, serving_description: serving.serving_description, serving_quantity,
    carbs_g: Math.round(serving.carbs_g * serving_quantity * 10) / 10, calories_kcal: Math.round(serving.calories_kcal * serving_quantity), is_eaten, created_at,
  };
}

export const sum = (values: number[]) => Math.round(values.reduce((a, b) => a + b, 0) * 10) / 10;

type Day = { meals: Meal[]; insulin: InsulinLog[]; activities: Activity[] };
const days = new Map<string, Day>();

/** The day as it was planned. Always the same for the same person and day. */
export function plannedDay(p: Person, day: string): Day {
  const key = `${p.id} ${day}`;
  const known = days.get(key);
  if (known) return known;

  const meals = SLOTS.map(({ type, clock, menus }): Meal => {
    const id = idOf(`meal ${key} ${type}`);
    const at = instantOf(day, minutesLater(clock, Math.round(chance(`${id} time`) * 30))).toISOString();
    const items = pick(menus, id).map(([name, quantity], i) => mealItem(foodNamed(name).serving.id, quantity, true, idOf(`${id} ${i}`), at)!);
    return {
      id, meal_type: type, meal_date: day, planned_time: null, status: 'eaten', eaten_at: at, items,
      total_carbs_g: sum(items.map((i) => i.carbs_g)), total_calories_kcal: sum(items.map((i) => i.calories_kcal)),
      postprandial_delta_mg_dl: null, notes: null, idempotency_key: null, photos: [], insulin_logs: [], created_at: at, updated_at: at,
    };
  });

  const dose = (id: string, insulin_type: InsulinType, dose_units: number, at: string, meal_id: string | null): InsulinLog => ({
    id, insulin_type, insulin_brand: null, dose_units, administered_at: at, reason: meal_id ? 'meal' : 'scheduled_basal', meal_id, notes: null,
    idempotency_key: null, edited_after_24h: false, created_at: at, updated_at: at,
  });
  const insulin = meals
    .filter((m) => m.meal_type !== 'afternoon_snack' && m.total_carbs_g > 0)
    .map((m) => dose(idOf(`dose ${m.id}`), 'rapid_bolus', Math.max(1, Math.round(m.total_carbs_g / 5) / 2), new Date(Date.parse(m.eaten_at!) - 5 * MINUTE).toISOString(), m.id));
  if (p.therapy !== 'insulin_pump') insulin.push(dose(idOf(`basal ${key}`), 'basal', 18, instantOf(day, '22:30').toISOString(), null));

  const weekday = new Date(`${day}T12:00:00Z`).getUTCDay();
  const activity = (name: string, clock: string, minutes: number, intensity: Activity['intensity'], steps: number | null): Activity => {
    const at = instantOf(day, clock).toISOString();
    return {
      id: idOf(`activity ${key} ${clock}`), activity_name: name, started_at: at, duration_minutes: minutes, intensity, total_steps: steps, avg_heart_rate_bpm: intensity === 'light' ? 96 : 118,
      calories_burned_kcal: Math.round(minutes * (intensity === 'light' ? 3.8 : 6)), device_id: null, idempotency_key: null, created_at: at, updated_at: at,
    };
  };
  const activities: Activity[] = [];
  if (p.worksHard && weekday > 0 && weekday < 6 && chance(`${key} work`) < 0.7) activities.push(activity('Trabalho físico', '14:15', 150, 'moderate', null));
  else if (chance(`${key} walk`) < 0.6) activities.push(activity('Caminhar', '18:10', 40, 'light', 4200));

  const result = { meals, insulin, activities };
  days.set(key, result);
  return result;
}

/** Records of the day, with the changes the person made: another version, one deleted (`null`), one more. */
function withChanges<T extends { id: string }>(planned: T[], changes: Record<string, Owned<T> | null>, mine: (record: Owned<T>) => boolean): T[] {
  return [...planned.filter((r) => !(r.id in changes)), ...Object.values(changes).filter((r): r is Owned<T> => r !== null && mine(r))];
}

const ORDER: MealType[] = ['breakfast', 'morning_snack', 'lunch', 'afternoon_snack', 'dinner', 'evening_snack', 'other'];

export function mealsOf(db: Db, p: Person, day: string, now = Date.now()): Meal[] {
  const today = dayOf(now);
  // Today, what is still to come is planned. Tomorrow has two meals ready; later days are empty.
  const planned = p.isNew || day > addDays(today, 1) ? [] : plannedDay(p, day).meals
    .filter((_, i) => day <= today || i < 2)
    .map((m): Meal => Date.parse(m.eaten_at!) <= now ? m : { ...m, status: 'planned', planned_time: null, eaten_at: null, items: m.items.map((i) => ({ ...i, is_eaten: false })) });
  return withChanges(planned, db.meals, (m) => m.patient_id === p.id && m.meal_date === day)
    .sort((a, b) => ORDER.indexOf(a.meal_type) - ORDER.indexOf(b.meal_type) || (a.eaten_at ?? '').localeCompare(b.eaten_at ?? ''));
}

export function insulinOf(db: Db, p: Person, day: string, now = Date.now()): InsulinLog[] {
  const planned = !p.isNew && day <= dayOf(now) ? plannedDay(p, day).insulin.filter((i) => Date.parse(i.administered_at) <= now) : [];
  return withChanges(planned, db.insulin, (i) => i.patient_id === p.id && dayOf(i.administered_at) === day)
    .sort((a, b) => a.administered_at.localeCompare(b.administered_at));
}

export function activitiesOf(db: Db, p: Person, day: string, now = Date.now()): Activity[] {
  const planned = !p.isNew && day <= dayOf(now) ? plannedDay(p, day).activities.filter((a) => Date.parse(a.started_at) <= now) : [];
  return withChanges(planned, db.activities, (a) => a.patient_id === p.id && dayOf(a.started_at) === day)
    .sort((a, b) => a.started_at.localeCompare(b.started_at));
}

/** Every day from one instant to another, both included. */
export function daysOf(from: number, to: number): string[] {
  const list: string[] = [];
  for (let day = dayOf(from); day <= dayOf(to); day = addDays(day, 1)) list.push(day);
  return list;
}
