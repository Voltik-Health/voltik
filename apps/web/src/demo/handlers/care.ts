// Who follows whom: invites, the care team, the caregiver's and the clinician's side.
import type {
  AcceptedCareInvite, Alert, CareInviteCreate, CarePermission, CaregiverLink, CaregivingAlert, ClinicalRecord, ClinicianPatient, EmergencyContact, EmergencyContactCreate,
  FollowedPatient, GlucoseSnapshot, Me, PatientDashboard, ReportCreate,
} from '../../api/types';
import { DAY, dayOf, HOUR } from '../../lib/dates';
import { classify } from '../../lib/glucose';
import { plain } from '../../lib/names';
import { alertsOf, asSeenWith, pageOf } from '../alerts';
import { assignment, limitsOf, nameOf, patientIdOf, personOf, type Db, type Owned } from '../db';
import { activitiesOf, daysOf, insulinOf, mealsOf } from '../diary';
import type { Person } from '../people';
import { idOf } from '../random';
import { heartRateOf, latestOf, predictionOf, readingsOf } from '../simulator';
import { seriesOf } from '../stats';
import { cancelVisitsOf, nextVisitOf } from '../visits';
import { answerable, seriesFor, statsFor } from './glucose';
import { created, endpoint, invalid, mine, nothing, rangeOf, refuse } from './endpoint';
import { createReport, reportsOf } from './reports';

const LETTERS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'; // without the ones that look alike: 0 O 1 I
const newCode = () => Array.from(crypto.getRandomValues(new Uint8Array(8)), (n) => LETTERS[n % LETTERS.length]).join('');
const iso = (now: number) => new Date(now).toISOString();

type Link = Owned<CaregiverLink>;
const linksOf = (db: Db, me: Me) => db.links.filter((l) => l.user_id === me.id && l.status === 'active');

/** The person someone follows. Without a link, the answer is the same as for a person that does not exist. */
function followed(db: Db, me: Me, patientId: string): { p: Person; level: CarePermission | 'clinician' } {
  const p = personOf(db, patientId);
  const link = linksOf(db, me).find((l) => l.patient_id === patientId);
  const inClinic = me.profile_types.includes('health_professional') && db.assignments.some((a) => a.patient_id === patientId && a.status === 'active');
  if (p && inClinic) return { p, level: 'clinician' };
  if (p && link) return { p, level: link.permission_level };
  throw refuse(404, 'not_found');
}

function patientsOfClinician(db: Db, me: Me) {
  if (!me.profile_types.includes('health_professional')) throw refuse(403, 'forbidden');
  return db.assignments.filter((a) => a.status === 'active').map((a) => ({ a, p: personOf(db, a.patient_id)! }));
}

function snapshot(db: Db, p: Person, now: number): GlucoseSnapshot | null {
  const last = latestOf(db, p, now);
  if (!last) return null;
  return { value_mg_dl: last.value, trend: last.trend, measured_at: iso(last.at), range_status: classify(last.value, limitsOf(db, p.id)) };
}

const pending = (alerts: Alert[]) => alerts.filter((a) => a.ack_status === 'pending');

function followedPatient(db: Db, link: Link, now: number): FollowedPatient {
  const p = personOf(db, link.patient_id)!;
  const waiting = pending(alertsOf(db, p, now - 30 * DAY, now + 1, now));
  const sees = link.permission_level !== 'alerts_only';
  return {
    link_id: link.id, patient_id: p.id, full_name: nameOf(db, p), permission_level: link.permission_level, linked_at: link.linked_at!,
    latest_glucose: sees ? snapshot(db, p, now) : null, recent_series: sees ? seriesOf(readingsOf(db, p, now - 3 * HOUR, now + 1, now), now - 3 * HOUR, '15m').items : null,
    connected_account: db.devices.find((d) => d.patient_id === p.id && d.connected_account)?.connected_account ?? null,
    pending_alerts: waiting.length, pending_critical_alerts: waiting.filter((a) => a.severity === 'critical').length,
  };
}

const ageOf = (birthDate: string, now: number) => {
  const today = dayOf(now);
  return Number(today.slice(0, 4)) - Number(birthDate.slice(0, 4)) - (today.slice(5) < birthDate.slice(5) ? 1 : 0);
};

/** The filters of the two lists of people. */
function matches(search: URLSearchParams, item: { full_name: string; pending_alerts: number; latest_glucose: GlucoseSnapshot | null }): boolean {
  const filter = search.get('filter') ?? 'all';
  if (!plain(item.full_name).includes(plain(search.get('q') ?? ''))) return false;
  if (filter === 'with_alerts') return item.pending_alerts > 0;
  if (filter === 'out_of_range') return !!item.latest_glucose && item.latest_glucose.range_status !== 'in_range';
  return true;
}

const contactsOf = (db: Db, p: Person) => db.contacts.filter((c) => c.patient_id === p.id).sort((a, b) => a.call_priority - b.call_priority);
const renumber = (contacts: EmergencyContact[]) => contacts.forEach((c, i) => (c.call_priority = i + 1));

function checkContact(db: Db, p: Person, body: Partial<EmergencyContactCreate>, id?: string) {
  if (body.full_name !== undefined && !body.full_name.trim()) throw invalid('full_name', 'must not be empty');
  if (body.phone !== undefined && !/^\+[1-9]\d{7,14}$/.test(body.phone)) throw invalid('phone', 'must be in E.164 format');
  if (contactsOf(db, p).some((c) => c.phone === body.phone && c.id !== id)) throw refuse(409, 'contact_exists');
}

const contactIn = (db: Db, p: Person, id: string) => {
  const contact = contactsOf(db, p).find((c) => c.id === id);
  if (!contact) throw refuse(404, 'not_found');
  return contact;
};

const linkOf = (db: Db, p: Person, id: string) => {
  const link = db.links.find((l) => l.patient_id === p.id && l.id === id);
  if (!link) throw refuse(404, 'not_found');
  return link;
};

export const careHandlers = [
  // --- The patient's side
  endpoint('get', '/v1/me/care-invites', ({ db, me, now }) => {
    const p = mine(db, me);
    return { items: db.invites.filter((i) => i.patient_id === p.id && Date.parse(i.expires_at) > now) };
  }),
  endpoint<CareInviteCreate>('post', '/v1/me/care-invites', ({ db, me, body, now }) => {
    const p = mine(db, me);
    if (db.invites.filter((i) => i.patient_id === p.id).length >= 10) throw refuse(409, 'invite_limit_reached');
    const forCaregiver = body.invite_type === 'caregiver';
    if (forCaregiver && !body.permission_level) throw invalid('permission_level', 'is required');
    const invite = {
      id: crypto.randomUUID(), patient_id: p.id, invite_type: body.invite_type, code: newCode(), permission_level: forCaregiver ? body.permission_level! : null,
      relationship: forCaregiver ? (body.relationship ?? null) : null, created_at: iso(now), expires_at: iso(now + 3 * DAY),
    };
    db.invites.push(invite);
    return created(invite);
  }),
  endpoint('delete', '/v1/me/care-invites/{invite_id}', ({ db, me, params }) => {
    const p = mine(db, me);
    db.invites = db.invites.filter((i) => !(i.patient_id === p.id && i.id === params.invite_id));
    return nothing();
  }),
  endpoint('get', '/v1/me/care-team', ({ db, me }) => {
    const p = mine(db, me);
    const activeFirst = (a: { status: string }, b: { status: string }) => Number(b.status === 'active') - Number(a.status === 'active');
    return { caregivers: db.links.filter((l) => l.patient_id === p.id).sort(activeFirst), clinicians: db.assignments.filter((a) => a.patient_id === p.id).sort(activeFirst) };
  }),
  endpoint<{ permission_level?: CarePermission; relationship?: string | null }>('patch', '/v1/me/caregivers/{link_id}', ({ db, me, params, body }) => {
    const link = linkOf(db, mine(db, me), params.link_id!);
    if (link.status !== 'active') throw refuse(409, 'invalid_state');
    return Object.assign(link, body);
  }),
  endpoint<{ reason?: string | null } | undefined>('post', '/v1/me/caregivers/{link_id}/revoke', ({ db, me, params, body, now }) => {
    const link = linkOf(db, mine(db, me), params.link_id!);
    if (link.status === 'active') Object.assign(link, { status: 'revoked', revoked_at: iso(now), revocation_reason: body?.reason ?? null });
    return nothing();
  }),
  endpoint('post', '/v1/assignments/{assignment_id}/end', ({ db, params, now }) => {
    const found = db.assignments.find((a) => a.id === params.assignment_id);
    if (!found) throw refuse(404, 'not_found');
    cancelVisitsOf(db, found.id, now);
    Object.assign(found, { status: 'completed', end_date: dayOf(now) });
    return nothing();
  }),

  endpoint('get', '/v1/me/emergency-contacts', ({ db, me }) => ({ items: contactsOf(db, mine(db, me)) })),
  endpoint<EmergencyContactCreate>('post', '/v1/me/emergency-contacts', ({ db, me, body, now }) => {
    const p = mine(db, me);
    checkContact(db, p, body);
    const count = contactsOf(db, p).length;
    if (count >= 10) throw refuse(409, 'contact_limit_reached');
    const contact = { relationship: null, ...body, id: crypto.randomUUID(), patient_id: p.id, call_priority: count + 1, created_at: iso(now), updated_at: iso(now) };
    db.contacts.push(contact);
    return created(contact);
  }),
  endpoint<{ contact_ids: string[] }>('put', '/v1/me/emergency-contacts/order', ({ db, me, body }) => {
    const p = mine(db, me);
    const contacts = contactsOf(db, p);
    if (contacts.length !== body.contact_ids.length || contacts.some((c) => !body.contact_ids.includes(c.id))) throw refuse(409, 'list_outdated');
    renumber(body.contact_ids.map((id) => contacts.find((c) => c.id === id)!));
    return { items: contactsOf(db, p) };
  }),
  endpoint<Partial<EmergencyContactCreate>>('patch', '/v1/me/emergency-contacts/{contact_id}', ({ db, me, params, body, now }) => {
    const p = mine(db, me);
    checkContact(db, p, body, params.contact_id);
    return Object.assign(contactIn(db, p, params.contact_id!), body, { updated_at: iso(now) });
  }),
  endpoint('delete', '/v1/me/emergency-contacts/{contact_id}', ({ db, me, params }) => {
    const p = mine(db, me);
    const contact = contactIn(db, p, params.contact_id!);
    db.contacts = db.contacts.filter((c) => c.id !== contact.id);
    renumber(contactsOf(db, p));
    return nothing();
  }),

  // --- Whoever follows someone
  endpoint<{ code: string }>('post', '/v1/care-invites/accept', ({ db, me, body, now }): AcceptedCareInvite => {
    const code = body.code.toUpperCase().replace(/[\s-]/g, '');
    const invite = db.invites.find((i) => i.code === code && Date.parse(i.expires_at) > now);
    const clinician = me.profile_types.includes('health_professional');
    if (!invite || (invite.invite_type === 'health_professional' && !clinician)) throw refuse(404, 'invite_not_found');
    if (patientIdOf(db, me.id) === invite.patient_id) throw refuse(422, 'self_link');
    const p = personOf(db, invite.patient_id)!;
    db.invites = db.invites.filter((i) => i !== invite);
    const accepted = { invite_type: invite.invite_type, patient_id: p.id, patient_full_name: nameOf(db, p), link_id: null, permission_level: null, assignment_id: null };
    if (invite.invite_type === 'health_professional') {
      const started = { ...assignment(p.id, dayOf(now)), full_name: me.full_name };
      db.assignments = [...db.assignments.filter((a) => a.id !== started.id), started];
      return { ...accepted, assignment_id: started.id };
    }
    const link: Link = {
      id: idOf(`link ${p.id} ${me.id}`), patient_id: p.id, user_id: me.id, full_name: me.full_name, relationship: invite.relationship, permission_level: invite.permission_level!,
      status: 'active', linked_at: iso(now), revoked_at: null, revocation_reason: null,
    };
    db.links = [...db.links.filter((l) => l.id !== link.id), link];
    return { ...accepted, link_id: link.id, permission_level: link.permission_level };
  }),
  endpoint('delete', '/v1/caregiving/{link_id}', ({ db, me, params, now }) => {
    const link = linksOf(db, me).find((l) => l.id === params.link_id);
    if (!link) throw refuse(404, 'not_found');
    Object.assign(link, { status: 'revoked', revoked_at: iso(now), revocation_reason: 'Saída do cuidador' });
    return nothing();
  }),
  endpoint('get', '/v1/caregiving/patients', ({ db, me, search, now }) => ({
    items: linksOf(db, me)
      .map((l) => followedPatient(db, l, now))
      .filter((f) => matches(search, f))
      .sort((a, b) => b.pending_critical_alerts - a.pending_critical_alerts || b.pending_alerts - a.pending_alerts || a.full_name.localeCompare(b.full_name)),
  })),
  endpoint('get', '/v1/caregiving/alerts', ({ db, me, search, now }) => {
    const [from, to] = rangeOf(search, now + 1, 14);
    const people = new Map<string, CaregivingAlert>();
    const alerts = linksOf(db, me)
      .flatMap((l) => {
        const p = personOf(db, l.patient_id)!;
        return alertsOf(db, p, from, to, now).map(asSeenWith(l.permission_level)).map((alert) => {
          people.set(alert.id, { patient_id: p.id, patient_full_name: nameOf(db, p), alert });
          return alert;
        });
      })
      .sort((a, b) => b.triggered_at.localeCompare(a.triggered_at));
    const page = pageOf(alerts, search);
    return { items: page.items.map((a) => people.get(a.id)!), next_cursor: page.next_cursor };
  }),
  ...(['acknowledge', 'resolve'] as const).map((action) =>
    endpoint<{ status?: 'resolved' | 'dismissed'; resolution_notes?: string | null } | undefined>('post', `/v1/me/alerts/{alert_id}/${action}`, ({ db, me, params, body, now }) => {
      const own = patientIdOf(db, me.id);
      const people = [...(own ? [personOf(db, own)!] : []), ...linksOf(db, me).map((l) => personOf(db, l.patient_id)!)];
      const alert = answerable(db, people, params.alert_id!, now);
      if (!alert.recipients.some((r) => r.user_id === me.id)) throw refuse(404, 'not_found'); // only who was warned
      if (action === 'acknowledge' ? alert.ack_status !== 'pending' : alert.ack_status === 'resolved' || alert.ack_status === 'dismissed') return alert;
      const changes = {
        ack_status: action === 'acknowledge' ? ('acknowledged' as const) : (body?.status ?? 'resolved'), acknowledged_at: alert.acknowledged_at ?? iso(now),
        acknowledged_by: alert.acknowledged_by ?? { user_id: me.id, full_name: me.full_name }, resolution_notes: body?.resolution_notes ?? null,
      };
      db.alerts[alert.id] = changes;
      return { ...alert, ...changes };
    }),
  ),

  endpoint('get', '/v1/patients/{patient_id}/dashboard', ({ db, me, params, search, now }): PatientDashboard => {
    const { p, level } = followed(db, me, params.patient_id!);
    if (level === 'clinician') throw refuse(404, 'not_found');
    const [from, to] = rangeOf(search, now + 1);
    const days = daysOf(from, to - 1);
    const [values, all] = [level !== 'alerts_only', level === 'full_access'];
    return {
      patient_id: p.id, full_name: nameOf(db, p), permission_level: level, from: iso(from), to: iso(to), alerts: alertsOf(db, p, from, to, now).map(asSeenWith(level)),
      limits: values ? limitsOf(db, p.id) : null, latest_glucose: values ? snapshot(db, p, now) : null, glucose_series: values ? seriesFor(db, p, from, to, search, now) : null,
      latest_heart_rate: values ? (heartRateOf(db, p, now - HOUR, now, now).at(-1) ?? null) : null, latest_prediction: values ? predictionOf(db, p, now) : null,
      meals: all ? days.flatMap((d) => mealsOf(db, p, d, now)) : null, insulin_logs: all ? days.flatMap((d) => insulinOf(db, p, d, now)) : null,
      activities: all ? days.flatMap((d) => activitiesOf(db, p, d, now)) : null,
    };
  }),
  endpoint('get', '/v1/patients/{patient_id}/alerts', ({ db, me, params, search, now }) => {
    const { p, level } = followed(db, me, params.patient_id!);
    return pageOf(alertsOf(db, p, ...rangeOf(search, now + 1, 30), now).map(asSeenWith(level === 'clinician' ? 'full_access' : level)), search);
  }),
  endpoint('get', '/v1/patients/{patient_id}/reports', ({ db, me, params, now }) => {
    const { p, level } = followed(db, me, params.patient_id!);
    if (level !== 'clinician' && level !== 'full_access') throw refuse(404, 'not_found');
    return { items: reportsOf(db, p, now), next_cursor: null };
  }),
  endpoint('get', '/v1/patients/{patient_id}/emergency-contacts', ({ db, me, params }) => {
    const { p, level } = followed(db, me, params.patient_id!);
    if (level !== 'full_access') throw refuse(404, 'not_found');
    return { items: contactsOf(db, p) };
  }),

  // --- The clinician's side
  endpoint('get', '/v1/professional/patients', ({ db, me, search, now }) => {
    const items = patientsOfClinician(db, me).map(({ a, p }): ClinicianPatient => {
      const stats = statsFor(db, p, now - 14 * DAY, now, now);
      const alerts = alertsOf(db, p, now - 30 * DAY, now + 1, now);
      return {
        assignment_id: a.id, patient_id: p.id, full_name: nameOf(db, p), age: ageOf(db.patients[p.id]!.birth_date, now), diabetes_type: db.patients[p.id]!.diabetes_type, start_date: a.start_date,
        latest_glucose: snapshot(db, p, now), time_in_range_percent: stats.time_in_range_percent, time_below_range_percent: stats.time_below_range_percent,
        critical_alerts_7d: alerts.filter((x) => x.severity === 'critical' && Date.parse(x.triggered_at) > now - 7 * DAY).length, pending_alerts: pending(alerts).length, next_consultation_at: nextVisitOf(db, p, now),
      };
    });
    return { items: items.filter((i) => matches(search, i)).sort((a, b) => (b.time_below_range_percent ?? 0) - (a.time_below_range_percent ?? 0)) };
  }),
  endpoint('get', '/v1/patients/{patient_id}/clinical-record', ({ db, me, params, search, now }): ClinicalRecord => {
    const { p, level } = followed(db, me, params.patient_id!);
    if (level !== 'clinician') throw refuse(404, 'not_found');
    const [from, to] = rangeOf(search, now + 1, 14);
    const days = daysOf(from, to - 1);
    const a = db.assignments.find((x) => x.patient_id === p.id)!;
    return {
      patient_id: p.id, full_name: nameOf(db, p), age: ageOf(db.patients[p.id]!.birth_date, now), assignment_id: a.id, assignment_start_date: a.start_date, profile: db.patients[p.id]!,
      from: iso(from), to: iso(to), stats: statsFor(db, p, from, to, now), glucose_series: seriesFor(db, p, from, to, search, now), alerts: alertsOf(db, p, from, to, now),
      meals: days.flatMap((d) => mealsOf(db, p, d, now)), insulin_logs: days.flatMap((d) => insulinOf(db, p, d, now)), activities: days.flatMap((d) => activitiesOf(db, p, d, now)),
      latest_report: reportsOf(db, p, now)[0] ?? null, next_consultation_at: nextVisitOf(db, p, now),
    };
  }),
  endpoint<{ clinical_notes: string | null }>('patch', '/v1/patients/{patient_id}/clinical-notes', ({ db, me, params, body, now }) => {
    const { p, level } = followed(db, me, params.patient_id!);
    if (level !== 'clinician') throw refuse(404, 'not_found');
    db.patients[p.id]!.clinical_notes = body.clinical_notes;
    return { clinical_notes: body.clinical_notes, updated_at: iso(now) };
  }),
  endpoint<ReportCreate>('post', '/v1/patients/{patient_id}/reports', ({ db, me, params, body, now }) => {
    const { p, level } = followed(db, me, params.patient_id!);
    if (level !== 'clinician') throw refuse(404, 'not_found');
    return created(createReport(db, p, body, 'professional', now));
  }),
];
