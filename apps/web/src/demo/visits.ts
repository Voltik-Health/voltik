// Video consultations. Each patient of Ana has one a week, always at the same hour, so
// there is one coming and a few behind whatever the day the demo is opened.
import type { ConsultationStatus } from '../features/telemedicine/api';
import { addDays, DAY, dayOf, HOUR, instantOf, MINUTE } from '../lib/dates';
import type { Db } from './db';
import { fernando, hugo, joana, manuel, maria, sofia, type Person } from './people';
import { idOf, pick } from './random';

export const VISIT_MINUTES = 30;
/** How far ahead a patient can book, and how many consultations to come they can have. */
export const BOOKING_DAYS = 28;
export const MAX_UPCOMING = 3;
/** The video room opens 10 minutes before and closes one hour after the start. */
export const roomOf = (at: string) => ({ opens: Date.parse(at) - 10 * MINUTE, closes: Date.parse(at) + HOUR });

export type Visit = { id: string; assignment_id: string; scheduled_at: string; status: ConsultationStatus; clinical_notes: string | null };

/** By day of the week, from Monday (1) to Friday (5). */
const WEEK: Record<number, [clock: string, p: Person][]> = {
  1: [['09:30', joana]],
  2: [['14:00', fernando]],
  3: [['15:00', hugo]],
  4: [['10:00', manuel], ['11:30', maria]],
  5: [['09:30', sofia]],
};
const NOTES = ['Valores mais estáveis do que na última consulta. Manter o plano.', 'Trazer o registo das refeições na próxima consulta.', 'Falámos das descidas depois de caminhar.'];
const NOTES_OF_MANUEL = ['Rever o lanche da tarde nos dias de oficina.', 'Medir também antes de sair da oficina.'];

/** The ones that are always there: from two weeks ago to a week from now, so each patient has two behind and one coming. */
function weekly(db: Db, now: number): Visit[] {
  const days = Array.from({ length: 22 }, (_, i) => addDays(dayOf(now), i - 14));
  return days.flatMap((day) =>
    (WEEK[new Date(`${day}T12:00:00Z`).getUTCDay()] ?? []).flatMap(([clock, p]): Visit[] => {
      const follow = db.assignments.find((a) => a.patient_id === p.id);
      const scheduled_at = instantOf(day, clock).toISOString();
      const { closes } = roomOf(scheduled_at);
      if (closes <= now - 14 * DAY || closes > now + 7 * DAY || !follow || day < follow.start_date || (follow.end_date && day > follow.end_date)) return [];
      const id = idOf(`visit ${p.id} ${day}`);
      const over = closes <= now;
      return [{
        id, assignment_id: follow.id, scheduled_at, status: over ? 'completed' : 'scheduled', clinical_notes: over ? pick(p === manuel ? NOTES_OF_MANUEL : NOTES, id) : null,
      }];
    }),
  );
}

/** Every consultation, the first ones first, with what was booked or changed in the demo (`db.visits`). */
export function visitsOf(db: Db, now: number): Visit[] {
  return [...weekly(db, now).filter((v) => !(v.id in db.visits)), ...Object.values(db.visits)].sort((a, b) => a.scheduled_at.localeCompare(b.scheduled_at));
}

const isAhead = (v: Visit, now: number) => (v.status === 'scheduled' || v.status === 'in_progress') && roomOf(v.scheduled_at).closes > now;

/** When this patient has the next one, as in the lists of the clinician and in the answers of Iris. */
export function nextVisitOf(db: Db, p: Person, now: number): string | null {
  const follow = db.assignments.find((a) => a.patient_id === p.id && a.status === 'active');
  return visitsOf(db, now).find((v) => v.assignment_id === follow?.id && isAhead(v, now))?.scheduled_at ?? null;
}

/** When a follow-up ends, what was not held yet is cancelled. */
export function cancelVisitsOf(db: Db, assignmentId: string, now: number): void {
  for (const v of visitsOf(db, now)) if (v.assignment_id === assignmentId && v.status === 'scheduled' && Date.parse(v.scheduled_at) > now) db.visits[v.id] = { ...v, status: 'cancelled' };
}
