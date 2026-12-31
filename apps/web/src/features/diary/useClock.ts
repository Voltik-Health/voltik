import { clockOf, dayName, dayOf, instantOf } from '../../lib/dates';
import { useCopy, useLocale } from '../i18n/useLocale';

const copy = {
  pt: { label: (day: string) => `A que horas? (${day.toLowerCase()})`, missing: 'Diga a que horas foi.', future: 'Essa hora ainda não chegou.' },
  en: { label: (day: string) => `What time? (${day.toLowerCase()})`, missing: 'Say what time it was.', future: 'That time has not come yet.' },
};

/**
 * The hour of something that already happened on `day`. Today it starts as now;
 * on another day it starts empty, so that nobody saves an hour they did not choose.
 */
export function useClock(day: string) {
  const t = useCopy(copy);
  const locale = useLocale();
  return {
    label: t.label(dayName(day, locale)),
    start: day === dayOf(new Date()) ? clockOf(new Date()) : '',
    /** What is wrong with the hour in the form, or nothing. */
    problem(clock: string): string | undefined {
      if (!clock) return t.missing;
      return instantOf(day, clock).getTime() > Date.now() ? t.future : undefined;
    },
  };
}
