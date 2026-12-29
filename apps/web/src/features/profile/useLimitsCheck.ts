import { parseNumber } from '../../lib/numbers';
import { useCopy } from '../i18n/useLocale';

// The same room as in the Android app: never under 60, 20 between the two, and
// under the value that sets off the alert for very high glucose.
const LOWEST = 60;
const GAP = 20;
const MARGIN = 5;

const pt = {
  low: (most: number) => `Escreva um número inteiro de ${LOWEST} a ${most}.`,
  high: (least: number, most: number) => `Escreva um número inteiro de ${least} a ${most}.`,
};
const en: typeof pt = {
  low: (most) => `Enter a whole number from ${LOWEST} to ${most}.`,
  high: (least, most) => `Enter a whole number from ${least} to ${most}.`,
};

const between = (value: number | null, least: number, most: number) => value !== null && Number.isInteger(value) && value >= least && value <= most;

/** Checks the two ends of the range of someone. The very high limit is 250 for whoever starts. */
export function useLimitsCheck(veryHigh = 250) {
  const t = useCopy({ pt, en });
  return ({ target_min_mg_dl, target_max_mg_dl }: { target_min_mg_dl: string; target_max_mg_dl: string }) => {
    const most = veryHigh - MARGIN;
    const low = parseNumber(target_min_mg_dl);
    const lowIsFine = between(low, LOWEST, most - GAP);
    const least = (lowIsFine ? low! : LOWEST) + GAP;
    return {
      target_min_mg_dl: lowIsFine ? undefined : t.low(most - GAP),
      target_max_mg_dl: between(parseNumber(target_max_mg_dl), least, most) ? undefined : t.high(least, most),
    };
  };
}
