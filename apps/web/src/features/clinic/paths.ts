import { query } from '../../api/client';
import { daysToInstants } from '../../lib/dates';

/** Where the API keeps the patients of a clinician, and where the pages about them are. */
export const PATIENTS = '/v1/professional/patients';
export const HOME = '/portal/clinico';

/** Everything about a patient on some days: the numbers, the chart, the diary and the alerts. */
export const recordPath = (base: string, days: { from: string; to: string }, resolution: '15m' | '1h' = '1h') =>
  `${base}/clinical-record${query({ ...daysToInstants(days.from, days.to), resolution })}`;
