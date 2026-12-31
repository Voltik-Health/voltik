// Foods, meals, insulin and activity of whoever is signed in.
import type {
  Activity, ActivityCreate, ActivityIntensity, InsulinLog, InsulinLogCreate, InsulinLogList, Meal, MealCreate, MealItem,
} from '../../api/types';
import { dayOf } from '../../lib/dates';
import type { Db } from '../db';
import { activitiesOf, daysOf, insulinOf, mealItem, mealsOf, sum } from '../diary';
import { searchFoods } from '../foods';
import type { Person } from '../people';
import { created, endpoint, invalid, mine, nothing, rangeOf, refuse } from './endpoint';

const newId = () => crypto.randomUUID();
const iso = (now: number) => new Date(now).toISOString();

const totals = (items: MealItem[]) => {
  const eaten = items.filter((i) => i.is_eaten);
  return { total_carbs_g: sum(eaten.map((i) => i.carbs_g)), total_calories_kcal: sum(eaten.map((i) => i.calories_kcal)) };
};

/** A meal of the last or next days, with the doses given for it. */
const withInsulin = (db: Db, p: Person, meal: Meal, now: number): Meal => ({ ...meal, insulin_logs: insulinOf(db, p, meal.meal_date, now).filter((i) => i.meal_id === meal.id) });

const nearby = (now: number) => daysOf(now - 90 * 86_400_000, now + 14 * 86_400_000);

function find<T extends { id: string }>(id: string, of: (day: string) => T[], now: number): T {
  for (const day of nearby(now)) {
    const record = of(day).find((r) => r.id === id);
    if (record) return record;
  }
  throw refuse(404, 'not_found');
}

const mealOf = (db: Db, p: Person, id: string, now: number) => find(id, (day) => mealsOf(db, p, day, now), now);

function save(db: Db, p: Person, meal: Meal, changes: Partial<Meal>, now: number): Meal {
  const next = { ...meal, ...changes, updated_at: iso(now) };
  db.meals[meal.id] = { ...next, patient_id: p.id };
  return withInsulin(db, p, next, now);
}

function toItems(items: MealCreate['items'], before: MealItem[], now: number): MealItem[] {
  return (items ?? []).map((i) => {
    const known = before.find((b) => b.id === i.id);
    const item = mealItem(i.serving_id, i.serving_quantity ?? 1, i.is_eaten ?? true, known?.id ?? newId(), known?.created_at ?? iso(now));
    if (!item) throw refuse(404, 'not_found');
    return item;
  });
}

/** Something already stored under the key the browser sent: the same tap, sent twice. */
const sentBefore = <T extends { idempotency_key: string | null }>(records: Record<string, T | null>, key?: string) => (key ? Object.values(records).find((r) => r?.idempotency_key === key) : undefined);

export const diaryHandlers = [
  endpoint('get', '/v1/foods', ({ search }) => {
    const q = search.get('q')?.trim() ?? '';
    if (q.length < 2) throw invalid('q', 'must have at least 2 characters');
    return { items: searchFoods(q, Number(search.get('limit') ?? 20)) };
  }),

  endpoint('get', '/v1/me/meals', ({ db, me, search, now }) => {
    const p = mine(db, me);
    const from = search.get('date') ?? search.get('from_date') ?? dayOf(now);
    const to = search.get('date') ?? search.get('to_date') ?? from;
    return { items: daysOf(Date.parse(`${from}T12:00:00Z`), Date.parse(`${to}T12:00:00Z`)).flatMap((day) => mealsOf(db, p, day, now)).map((m) => withInsulin(db, p, m, now)) };
  }),
  endpoint<MealCreate>('post', '/v1/me/meals', ({ db, me, body, now }) => {
    const p = mine(db, me);
    const known = sentBefore(db.meals, body.idempotency_key);
    if (known) return known;
    const eaten_at = body.status === 'eaten' ? (body.eaten_at ?? iso(now)) : null;
    const items = toItems(body.items, [], now);
    const meal: Meal = {
      id: newId(), meal_type: body.meal_type, meal_date: body.meal_date ?? dayOf(eaten_at ?? now), planned_time: body.planned_time ?? null, status: body.status, eaten_at, items,
      ...(items.length ? totals(items) : { total_carbs_g: body.total_carbs_g ?? 0, total_calories_kcal: body.total_calories_kcal ?? 0 }),
      postprandial_delta_mg_dl: null, notes: body.notes ?? null, idempotency_key: body.idempotency_key ?? null, photos: [], insulin_logs: [], created_at: iso(now), updated_at: iso(now),
    };
    return created(save(db, p, meal, {}, now));
  }),
  endpoint<{ items: NonNullable<MealCreate['items']> }>('put', '/v1/me/meals/{meal_id}/items', ({ db, me, params, body, now }) => {
    const p = mine(db, me);
    const meal = mealOf(db, p, params.meal_id!, now);
    const items = toItems(body.items, meal.items, now);
    return save(db, p, meal, { items, ...totals(items) }, now);
  }),
  endpoint<{ eaten_at?: string }>('post', '/v1/me/meals/{meal_id}/eaten', ({ db, me, params, body, now }) => {
    const p = mine(db, me);
    const meal = mealOf(db, p, params.meal_id!, now);
    if (meal.status === 'cancelled') throw refuse(409, 'invalid_state');
    if (meal.status === 'eaten') return meal;
    const items = meal.items.map((i) => ({ ...i, is_eaten: true }));
    return save(db, p, meal, { status: 'eaten', eaten_at: body?.eaten_at ?? iso(now), items, ...(items.length ? totals(items) : {}) }, now);
  }),
  endpoint('post', '/v1/me/meals/{meal_id}/cancel', ({ db, me, params, now }) => {
    const p = mine(db, me);
    const meal = mealOf(db, p, params.meal_id!, now);
    if (meal.status === 'eaten') throw refuse(409, 'invalid_state');
    return save(db, p, meal, { status: 'cancelled' }, now);
  }),
  endpoint('delete', '/v1/me/meals/{meal_id}', ({ db, me, params, now }) => {
    db.meals[mealOf(db, mine(db, me), params.meal_id!, now).id] = null;
    return nothing();
  }),

  endpoint('get', '/v1/me/insulin-logs', ({ db, me, search, now }): InsulinLogList => {
    const p = mine(db, me);
    const [from, to] = rangeOf(search, now);
    return { items: daysOf(from, to - 1).flatMap((day) => insulinOf(db, p, day, now)), daily_totals: [] };
  }),
  endpoint<InsulinLogCreate>('post', '/v1/me/insulin-logs', ({ db, me, body, now }) => {
    const p = mine(db, me);
    if (!(body.dose_units > 0 && body.dose_units <= 100)) throw invalid('dose_units', 'must be more than 0 and at most 100');
    const known = sentBefore(db.insulin, body.idempotency_key);
    if (known) return known;
    const log: InsulinLog = { insulin_brand: null, meal_id: null, notes: null, ...body, id: newId(), edited_after_24h: false, created_at: iso(now), updated_at: iso(now) };
    db.insulin[log.id] = { ...log, patient_id: p.id };
    return created(log);
  }),
  endpoint('delete', '/v1/me/insulin-logs/{insulin_log_id}', ({ db, me, params, now }) => {
    const p = mine(db, me);
    db.insulin[find(params.insulin_log_id!, (day) => insulinOf(db, p, day, now), now).id] = null;
    return nothing();
  }),

  endpoint('get', '/v1/me/activities', ({ db, me, search, now }) => {
    const p = mine(db, me);
    const [from, to] = rangeOf(search, now);
    return { items: daysOf(from, to - 1).flatMap((day) => activitiesOf(db, p, day, now)) };
  }),
  endpoint<ActivityCreate>('post', '/v1/me/activities', ({ db, me, body, now }) => {
    const p = mine(db, me);
    if (!(body.duration_minutes >= 1 && body.duration_minutes <= 1440)) throw invalid('duration_minutes', 'must be between 1 and 1440');
    const known = sentBefore(db.activities, body.idempotency_key);
    if (known) return known;
    const activity: Activity = {
      total_steps: null, avg_heart_rate_bpm: null, calories_burned_kcal: null, device_id: null, ...body, intensity: body.intensity as ActivityIntensity, id: newId(), created_at: iso(now), updated_at: iso(now),
    };
    db.activities[activity.id] = { ...activity, patient_id: p.id };
    return created(activity);
  }),
  endpoint('delete', '/v1/me/activities/{activity_id}', ({ db, me, params, now }) => {
    const p = mine(db, me);
    db.activities[find(params.activity_id!, (day) => activitiesOf(db, p, day, now), now).id] = null;
    return nothing();
  }),
];
