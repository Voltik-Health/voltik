// Mistakes that a dose may have. It is only compared with what this person logged:
// the portal never has an opinion on how much someone should take.
import type { InsulinLog, InsulinType } from '../../api/types';
import { HOUR } from '../../lib/dates';

/** Above this, the portal always asks before it saves. */
const LARGE = 30;
/** The same insulin twice in this time may be one dose, logged twice. */
const CLOSE = 3 * HOUR;

/** From half a unit to 100, in half units. */
export const isDose = (units: number | null): units is number => units !== null && units >= 0.5 && units <= 100 && Number.isInteger(units * 2);

const same = (logs: InsulinLog[], type: InsulinType) => logs.filter((log) => log.insulin_type === type);

export const closeDose = (logs: InsulinLog[], type: InsulinType, at: number): InsulinLog | null =>
  same(logs, type).findLast((log) => Math.abs(Date.parse(log.administered_at) - at) < CLOSE) ?? null;

export const largestDose = (logs: InsulinLog[], type: InsulinType): number => Math.max(0, ...same(logs, type).map((log) => log.dose_units));

/** A dose to confirm: a large one, or twice as much as the largest this person logged. */
export const isUnusual = (units: number, largest: number): boolean => units > LARGE || (largest > 0 && units >= largest * 2);
