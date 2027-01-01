// Messages and video consultations between a patient and Ana, with the rules of DVT-89.
import type { Consultation, ConsultationChange, Conversation, Message } from '../../features/telemedicine/api';
import type { Me } from '../../api/types';
import { addDays, dayOf, instantOf, MINUTE } from '../../lib/dates';
import { nameOf, patientIdOf, personOf, type Db } from '../db';
import { BOOKING_DAYS, MAX_UPCOMING, roomOf, visitsOf, VISIT_MINUTES, type Visit } from '../visits';
import { created, endpoint, invalid, nothing, refuse } from './endpoint';
import { reportsOf } from './reports';

type People = Pick<Consultation, 'my_role' | 'patient_id' | 'patient_full_name' | 'professional_id' | 'professional_full_name' | 'professional_specialty_label'>;
type FollowUp = { id: string; active: boolean; people: People };

/** The follow-ups someone is part of. The patient keeps the ones that ended; the clinician only has the active ones. */
function followUpsOf(db: Db, me: Me): FollowUp[] {
  const own = patientIdOf(db, me.id);
  const clinician = me.profile_types.includes('health_professional');
  return db.assignments.filter((a) => a.patient_id === own || (clinician && a.status === 'active')).map((a) => ({
    id: a.id, active: a.status === 'active',
    people: {
      my_role: a.patient_id === own ? 'patient' : 'professional', patient_id: a.patient_id, patient_full_name: nameOf(db, personOf(db, a.patient_id)!),
      professional_id: a.professional_id, professional_full_name: a.full_name, professional_specialty_label: a.specialty_label,
    },
  }));
}

const followUpOf = (db: Db, me: Me, id: string) => {
  const found = followUpsOf(db, me).find((f) => f.id === id);
  if (!found) throw refuse(404, 'not_found');
  return found;
};

/** The conversation of a follow-up, without the reports that were deleted meanwhile. */
const chatOf = (db: Db, id: string): Message[] =>
  (db.chats[id] ?? []).map((m) => (m.attached_report && db.deletedReports.includes(m.attached_report.id) ? { ...m, attached_report: null } : m));

const unreadIn = (chat: Message[], { people }: FollowUp) => chat.filter((m) => m.sender_role !== people.my_role && !m.read_at);

const consultation = ({ id, active, people }: FollowUp, v: Visit, now: number): Consultation => {
  const { opens, closes } = roomOf(v.scheduled_at);
  const open = active && (v.status === 'scheduled' || v.status === 'in_progress') && now >= opens && now < closes;
  return {
    ...people, id: v.id, assignment_id: id, consultation_type: 'video', scheduled_at: v.scheduled_at, duration_minutes: VISIT_MINUTES, status: v.status, clinical_notes: v.clinical_notes,
    join_opens_at: new Date(opens).toISOString(), join_closes_at: new Date(closes).toISOString(), join_url: open ? `https://meet.ffmuc.net/voltik-demo-${v.id}` : null,
  };
};

/** The hours of a day in which nobody has a consultation yet: Ana sees everyone, so any of them takes the hour. */
function freeSlots(db: Db, day: string, now: number): string[] {
  const weekday = new Date(`${day}T12:00:00Z`).getUTCDay();
  if (weekday === 0 || weekday === 6 || day > addDays(dayOf(now), BOOKING_DAYS)) return [];
  const taken = visitsOf(db, now).filter((v) => v.status === 'scheduled' || v.status === 'in_progress').map((v) => v.scheduled_at);
  return Array.from({ length: 16 }, (_, i) => `${String(9 + Math.floor(i / 2)).padStart(2, '0')}:${i % 2 ? '30' : '00'}`)
    .map((clock) => instantOf(day, clock).toISOString())
    .filter((at) => Date.parse(at) > now && !taken.includes(at));
}

/** The follow-up of a patient with the professional they chose. */
const followedBy = (db: Db, me: Me, professional: string | null) => {
  const found = followUpsOf(db, me).find((f) => f.people.my_role === 'patient' && f.active && f.people.professional_id === professional);
  if (!found) throw refuse(404, 'not_found');
  return found;
};

const visitIn = (db: Db, me: Me, id: string, now: number) => {
  const v = visitsOf(db, now).find((x) => x.id === id);
  const followUp = v && followUpsOf(db, me).find((f) => f.id === v.assignment_id);
  if (!followUp) throw refuse(404, 'not_found');
  return { v, followUp };
};

export const telemedicineHandlers = [
  // --- Messages
  endpoint('get', '/v1/me/conversations', ({ db, me }) => {
    const items = followUpsOf(db, me).map((f): Conversation => {
      const chat = chatOf(db, f.id);
      return { ...f.people, id: f.id, active: f.active, unread_count: unreadIn(chat, f).length, last_message: chat.at(-1) ?? null };
    });
    const last = (c: Conversation) => c.last_message?.sent_at ?? '';
    return { items: items.filter((c) => c.active || c.last_message).sort((a, b) => last(b).localeCompare(last(a))) };
  }),
  endpoint('get', '/v1/conversations/{conversation_id}/messages', ({ db, me, params, search }) => {
    const followUp = followUpOf(db, me, params.conversation_id!);
    const chat = chatOf(db, followUp.id);
    const read = chat.filter((m) => m.sender_role === followUp.people.my_role && m.read_at);
    return { items: chat.slice(chat.findIndex((m) => m.id === search.get('after')) + 1), has_more: false, read_up_to: read.at(-1)?.sent_at ?? null };
  }),
  endpoint<{ body: string; attached_report_id?: string }>('post', '/v1/conversations/{conversation_id}/messages', ({ db, me, params, body, now }) => {
    const followUp = followUpOf(db, me, params.conversation_id!);
    if (!followUp.active) throw refuse(409, 'invalid_state');
    const text = body.body.trim();
    if (!text || text.length > 2000) throw invalid('body', 'must have 1 to 2000 characters');
    const report = body.attached_report_id ? reportsOf(db, personOf(db, followUp.people.patient_id)!, now).find((r) => r.id === body.attached_report_id) : undefined;
    if (body.attached_report_id && !report) throw invalid('attached_report_id', 'is not a report of this patient');
    const message: Message = {
      id: crypto.randomUUID(), sender_role: followUp.people.my_role, body: text, sent_at: new Date(now).toISOString(), read_at: null,
      attachment_type: report ? 'clinical_report_pdf' : 'none', attached_report: report ? { id: report.id, start_date: report.start_date, end_date: report.end_date } : null,
    };
    db.chats[followUp.id] = [...(db.chats[followUp.id] ?? []), message];
    return created(message);
  }),
  endpoint('post', '/v1/conversations/{conversation_id}/read', ({ db, me, params, now }) => {
    const followUp = followUpOf(db, me, params.conversation_id!);
    unreadIn(db.chats[followUp.id] ?? [], followUp).forEach((m) => (m.read_at = new Date(now).toISOString()));
    return nothing();
  }),
  // The real one answers with a PDF. Here the link opens the page of the report, which can be printed.
  endpoint('get', '/v1/reports/{report_id}/pdf', ({ db, me, params, now }) => {
    const followUp = followUpsOf(db, me).find((f) => reportsOf(db, personOf(db, f.people.patient_id)!, now).some((r) => r.id === params.report_id));
    if (!followUp) throw refuse(404, 'not_found');
    const { my_role, patient_id } = followUp.people;
    const page = my_role === 'patient' ? '/portal/paciente/historico' : `/portal/clinico/pacientes/${patient_id}/relatorios`;
    return { url: `${window.location.origin}${page}/${params.report_id}`, expires_at: new Date(now + 15 * MINUTE).toISOString() };
  }),

  // --- Consultations
  endpoint('get', '/v1/me/teleconsultations', ({ db, me, search, now }) => {
    const [from, to] = [search.get('from') ?? '', search.get('to') ?? '9'];
    const mine = new Map(followUpsOf(db, me).map((f) => [f.id, f]));
    return { items: visitsOf(db, now).filter((v) => mine.has(v.assignment_id) && from <= v.scheduled_at && v.scheduled_at < to).map((v) => consultation(mine.get(v.assignment_id)!, v, now)) };
  }),
  endpoint('get', '/v1/me/teleconsultations/slots', ({ db, me, search, now }) => {
    followedBy(db, me, search.get('professional_id'));
    return { items: freeSlots(db, search.get('date') ?? '', now), duration_minutes: VISIT_MINUTES };
  }),
  endpoint<{ professional_id: string; scheduled_at: string }>('post', '/v1/me/teleconsultations', ({ db, me, body, now }) => {
    const followUp = followedBy(db, me, body.professional_id);
    const at = new Date(body.scheduled_at).toISOString();
    if (!freeSlots(db, dayOf(at), now).includes(at)) throw refuse(409, 'slot_taken');
    const ahead = visitsOf(db, now).filter((v) => v.status === 'scheduled' && Date.parse(v.scheduled_at) > now && db.assignments.some((a) => a.id === v.assignment_id && a.patient_id === followUp.people.patient_id));
    if (ahead.length >= MAX_UPCOMING) throw refuse(409, 'consultation_limit_reached');
    const visit: Visit = { id: crypto.randomUUID(), assignment_id: followUp.id, scheduled_at: at, status: 'scheduled', clinical_notes: null };
    db.visits[visit.id] = visit;
    return created(consultation(followUp, visit, now));
  }),
  endpoint('post', '/v1/teleconsultations/{teleconsultation_id}/cancel', ({ db, me, params, now }) => {
    const { v } = visitIn(db, me, params.teleconsultation_id!, now);
    if (v.status !== 'scheduled' || now >= Date.parse(v.scheduled_at)) throw refuse(409, 'invalid_state');
    db.visits[v.id] = { ...v, status: 'cancelled' };
    return nothing();
  }),
  endpoint<ConsultationChange>('patch', '/v1/teleconsultations/{teleconsultation_id}', ({ db, me, params, body, now }) => {
    const { v, followUp } = visitIn(db, me, params.teleconsultation_id!, now);
    if (followUp.people.my_role !== 'professional') throw refuse(404, 'not_found');
    const changes = !!body.status && body.status !== v.status;
    const early = now < roomOf(v.scheduled_at).opens || (body.status === 'no_show' && now < Date.parse(v.scheduled_at));
    if (v.status === 'cancelled' || (changes && (early || v.status === 'completed' || v.status === 'no_show'))) throw refuse(409, 'invalid_state');
    const changed: Visit = { ...v, status: body.status ?? v.status, clinical_notes: body.clinical_notes === undefined ? v.clinical_notes : body.clinical_notes };
    db.visits[v.id] = changed;
    return consultation(followUp, changed, now);
  }),
];
