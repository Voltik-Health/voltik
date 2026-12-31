// The glucose simulator. The value of a person at an instant comes from what
// they ate and did (diary.ts), the hour of the day and a little restlessness.
// Nothing is stored: the same person and instant always give the same value,
// and a meal logged in the portal moves the line from then on, as a real one.
import type { GlucosePrediction, GlucoseTrend, HeartRateSample } from '../api/types';
import { addDays, HOUR, MINUTE, startOf } from '../lib/dates';
import { limitsOf, type Db } from './db';
import { activitiesOf, daysOf, mealsOf, plannedDay } from './diary';
import type { Person } from './people';
import { chance } from './random';

/** A sensor sends a value every 5 minutes. */
export const STEP = 5 * MINUTE;

export type Point = { at: number; value: number };

/** Something that moves the glucose: up with food, down with effort. It peaks `peak` ms after `at` and fades. */
type Push = { at: number; amount: number; peak: number };

const shape = ({ at, amount, peak }: Push, t: number) => {
  const x = (t - at) / peak;
  return x <= 0 || x > 7 ? 0 : amount * x * Math.exp(1 - x);
};

function pushesOf(db: Db, p: Person, day: string, now: number): Push[] {
  // Whoever signed up in the demo has an empty diary, but still eats and moves.
  const unlogged = p.isNew ? plannedDay(p, day) : { meals: [], activities: [] };
  return [
    ...[...unlogged.meals, ...mealsOf(db, p, day, now)].filter((m) => m.eaten_at).map((m) => ({ at: Date.parse(m.eaten_at!), amount: m.total_carbs_g * p.rhythm.perCarb, peak: 55 * MINUTE })),
    ...[...unlogged.activities, ...activitiesOf(db, p, day, now)].map((a) => ({
      at: Date.parse(a.started_at), peak: Math.max(30, a.duration_minutes * 0.8) * MINUTE,
      amount: -p.rhythm.effort * { light: 0.5, moderate: 1, vigorous: 1.3 }[a.intensity],
    })),
  ];
}

/** Some days run higher than others. */
const levelOf = (p: Person, day: string) => (chance(`${p.id} level ${day}`) - 0.5) * p.rhythm.noise * 2.4;

function restlessness(p: Person, t: number): number {
  const turn = chance(p.id) * 100;
  const wave = (minutes: number) => Math.sin(t / (minutes * MINUTE) + turn * minutes);
  return p.rhythm.noise * (0.55 * wave(37) + 0.3 * wave(13) + 0.45 * wave(101));
}

/**
 * What the panel asked for. The line goes there in the last 40 minutes, and is already
 * there in the reading on the screen (up to 6 minutes old), so the change is seen at once.
 */
function situationValue({ kind, value }: Db['situation'], since: number): number | null {
  const minutes = since + 6;
  const before = Math.min(0, minutes);
  if (kind === 'falling') return Math.max(74, 96 - 1.3 * minutes);
  if (kind === 'low') return 52 - 1.5 * before;
  if (kind === 'high') return 266 + 3 * before;
  if (kind === 'manual') return value ?? null;
  return null;
}
const RAMP = 40;

/** The readings of a person from one instant to another (not included), up to now. */
export function readingsOf(db: Db, p: Person, from: number, to: number, now = Date.now()): Point[] {
  const sensor = db.sensors[p.id];
  const points: Point[] = [];
  if (!sensor) return points; // no sensor connected yet
  const situation = p.id === db.situation.patientId ? db.situation : { ...db.situation, kind: 'normal' as const, since: 0 };
  const { kind, since } = situation;
  const last = Math.min(to - 1, now - (p.behind ?? 1) * MINUTE, kind === 'silent' ? since - 14 * MINUTE : Infinity, sensor.until ?? Infinity);
  from = Math.max(from, sensor.from);
  if (last < from) return points;
  for (const day of daysOf(from, last)) {
    const start = startOf(day).getTime();
    const next = startOf(addDays(day, 1)).getTime();
    const [level, levelAfter] = [levelOf(p, day), levelOf(p, addDays(day, 1))];
    const near = [...pushesOf(db, p, addDays(day, -1), now), ...pushesOf(db, p, day, now)];
    // On some days the sensor was changed, or out of reach, for a while.
    const gap = chance(`${p.id} gap ${day}`) < 0.08 ? start + 10 * HOUR : Infinity;
    for (let at = Math.ceil(Math.max(from, start) / STEP) * STEP; at <= last && at < next; at += STEP) {
      if (at >= gap && at < gap + 80 * MINUTE) continue;
      const part = (at - start) / (next - start);
      let value = p.rhythm.base + level * (1 - part) + levelAfter * part + restlessness(p, at);
      for (const push of near) value += shape(push, at);
      const minutes = (at - since) / MINUTE;
      const wanted = minutes > -RAMP ? situationValue(situation, minutes) : null;
      if (wanted !== null) {
        const weight = Math.min(1, (minutes + RAMP) / (RAMP / 2));
        value = value * (1 - weight) + wanted * weight;
      }
      points.push({ at, value: Math.round(Math.min(320, Math.max(42, value))) });
    }
  }
  return points;
}

/** The latest reading, with how it is moving (mg/dL per minute over the last 15 minutes). */
export function latestOf(db: Db, p: Person, now = Date.now()): (Point & { slope: number; trend: GlucoseTrend }) | null {
  const points = readingsOf(db, p, now - 4 * HOUR, now + 1, now);
  const last = points.at(-1);
  if (!last) return null;
  const before = points.find((q) => last.at - q.at <= 15 * MINUTE)!;
  const slope = last.at === before.at ? 0 : (last.value - before.value) / ((last.at - before.at) / MINUTE);
  const trend: GlucoseTrend = slope >= 2 ? 'rising_fast' : slope >= 1 ? 'rising' : slope <= -2 ? 'falling_fast' : slope <= -1 ? 'falling' : 'stable';
  return { ...last, slope, trend };
}

/** The forecast of the next 30 minutes. Like the real one, there is none without a reading of the last 15 minutes. */
export function predictionOf(db: Db, p: Person, now = Date.now()): GlucosePrediction | null {
  const last = latestOf(db, p, now);
  if (!last || now - last.at > 15 * MINUTE) return null;
  const predicted = Math.round(Math.min(330, Math.max(45, last.value + last.slope * 30 * 0.75)));
  const margin = Math.round(12 + Math.abs(last.slope) * 5);
  const limits = limitsOf(db, p.id);
  const at = new Date(last.at).toISOString();
  return {
    id: last.at / STEP, horizon_minutes: 30, predicted_mg_dl: predicted, ci_low_mg_dl: predicted - margin, ci_high_mg_dl: predicted + margin,
    predicted_risk: predicted - margin < limits.target_min_mg_dl - 5 ? 'imminent_hypoglycemia' : predicted >= limits.critical_high_mg_dl ? 'imminent_hyperglycemia' : 'none',
    model_version: 'demo', based_on_measured_at: at, created_at: at,
  };
}

/** The watch: a value every 5 minutes, higher while there is activity. */
export function heartRateOf(db: Db, p: Person, from: number, to: number, now = Date.now()): HeartRateSample[] {
  const active = daysOf(from, to).flatMap((day) => activitiesOf(db, p, day));
  const samples: HeartRateSample[] = [];
  for (let at = Math.ceil(from / STEP) * STEP; at < to && at <= now - 2 * MINUTE; at += STEP) {
    const busy = active.find((a) => at >= Date.parse(a.started_at) && at < Date.parse(a.started_at) + a.duration_minutes * MINUTE);
    const bpm = Math.round((busy?.avg_heart_rate_bpm ?? 72) + 7 * Math.sin(at / (23 * MINUTE)) + 5 * (chance(`${p.id} ${at}`) - 0.5));
    samples.push({ id: at / STEP, measured_at: new Date(at).toISOString(), bpm, device_id: p.id, created_at: new Date(at).toISOString() });
  }
  return samples;
}
