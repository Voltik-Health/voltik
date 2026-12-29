// Sign-in, the account, consents and the patient profile.
import type { Consent, ConsentType, License, Me, Patient, PatientCreate, PatientUpdate, Session } from '../../api/types';
import { DAY } from '../../lib/dates';
import { accountOf, FREE, patientIdOf, type Db } from '../db';
import { ACCOUNTS, DEFAULT_LIMITS, DEMO_CODES, type AccountKey } from '../people';
import { idOf } from '../random';
import { created, endpoint, invalid, mine, nothing, refuse, tokenOf } from './endpoint';

/** Reads who signed in from a Google or Microsoft ID token. Only the demo does this: the real API checks the signature. */
function claimsOf(idToken: string): { sub: string; name: string; email: string | null } {
  try {
    const bytes = Uint8Array.from(atob(idToken.split('.')[1]!.replace(/-/g, '+').replace(/_/g, '/')), (c) => c.charCodeAt(0));
    const { sub, name, email } = JSON.parse(new TextDecoder().decode(bytes)) as Record<string, string | undefined>;
    if (!sub) throw new Error('no subject');
    return { sub, name: name ?? email ?? 'Voltik', email: email ?? null };
  } catch {
    throw refuse(401, 'invalid_provider_token');
  }
}

/** 'demo:manuel' is a button of the demo; anything else is a token of a real account, which gets its own data in this browser. */
function accountFor(db: Db, provider: string, idToken: string): Me {
  if (idToken.startsWith('demo:')) {
    const demo = ACCOUNTS[idToken.slice(5) as AccountKey];
    db.accounts[demo.id] ??= demo; // deleted before: the button of the demo brings it back
    return accountOf(db, demo.id)!;
  }
  const { sub, name, email } = claimsOf(idToken);
  const id = idOf(`user ${provider} ${sub}`);
  db.accounts[id] ??= {
    id, email, full_name: name, phone: null, profile_photo_url: null, account_status: 'active', profile_types: [], created_at: new Date().toISOString(),
  };
  return accountOf(db, id)!;
}

const signIn = (provider: 'google' | 'microsoft') =>
  endpoint<{ id_token: string }>('post', `/v1/auth/${provider}`, ({ db, body, now }): Session => {
    const user = accountFor(db, provider, body.id_token);
    return { access_token: tokenOf(user.id), token_type: 'Bearer', expires_at: new Date(now + 7 * DAY).toISOString(), user };
  }, { open: true });

function accept(db: Db, me: Me, consent_type: ConsentType, document_version: string, now: number): Consent {
  const consent: Consent = { consent_type, document_version, created_at: new Date(now).toISOString(), revoked_at: null };
  db.consents[me.id] = [...(db.consents[me.id] ?? []).filter((c) => c.consent_type !== consent_type), consent];
  return consent;
}

/** The limits must keep their order, as in the API. */
function checkLimits(p: Patient): Patient {
  const { critical_low_mg_dl: a, target_min_mg_dl: b, target_max_mg_dl: c, critical_high_mg_dl: d } = p;
  if (!(a < b)) throw invalid('target_min_mg_dl', 'must be above critical_low_mg_dl');
  if (!(b < c)) throw invalid('target_max_mg_dl', 'must be above target_min_mg_dl');
  if (!(c < d)) throw invalid('critical_high_mg_dl', 'must be above target_max_mg_dl');
  return p;
}

export const accountHandlers = [
  endpoint('get', '/v1/health', () => ({ status: 'ok', environment: 'local', version: 'demo' }), { open: true }),
  signIn('google'),
  signIn('microsoft'),

  endpoint('get', '/v1/me', ({ me }) => me),
  endpoint<Partial<Me>>('patch', '/v1/me', ({ db, me, body }) => {
    if (body.full_name !== undefined && !body.full_name.trim()) throw invalid('full_name', 'must not be empty');
    return (db.accounts[me.id] = { ...me, ...body });
  }),
  endpoint('delete', '/v1/me', ({ db, me }) => {
    if (me.profile_types.includes('health_professional')) throw refuse(409, 'professional_has_patients');
    delete db.accounts[me.id];
    return nothing();
  }),

  endpoint('get', '/v1/me/consents', ({ db, me }) => ({ items: db.consents[me.id] ?? [] })),
  endpoint<Pick<Consent, 'consent_type' | 'document_version'>>('post', '/v1/me/consents', ({ db, me, body, now }) =>
    created(accept(db, me, body.consent_type, body.document_version, now)),
  ),
  endpoint('delete', '/v1/me/consents/{consent_type}', ({ db, me, params, now }) => {
    if (params.consent_type === 'terms_of_service' || params.consent_type === 'health_data_processing') throw refuse(409, 'mandatory_consent');
    db.consents[me.id] = (db.consents[me.id] ?? []).map((c) => (c.consent_type === params.consent_type ? { ...c, revoked_at: new Date(now).toISOString() } : c));
    return nothing();
  }),

  endpoint('get', '/v1/me/patient', ({ db, me }) => db.patients[mine(db, me).id]!),
  endpoint<PatientCreate>('post', '/v1/me/patient', ({ db, me, body, now }) => {
    if (patientIdOf(db, me.id)) throw refuse(409, 'patient_profile_exists');
    const { consents, gender = null, occupation = null, current_therapy = null, weight_kg = null, height_cm = null, weekly_reports_enabled = true, ...rest } = body;
    const at = new Date(now).toISOString();
    const patient = checkLimits({
      ...DEFAULT_LIMITS, ...rest, id: idOf(`patient ${me.id}`), gender, occupation, current_therapy, weight_kg, height_cm, weekly_reports_enabled, clinical_notes: null, created_at: at, updated_at: at,
    });
    for (const c of consents) accept(db, me, c.consent_type, c.document_version, now);
    db.patients[patient.id] = patient;
    db.accounts[me.id] = { ...me, profile_types: [...me.profile_types, 'patient'] };
    return created(patient);
  }),
  endpoint<PatientUpdate>('patch', '/v1/me/patient', ({ db, me, body, now }) => {
    const { id } = mine(db, me);
    return (db.patients[id] = checkLimits({ ...db.patients[id]!, ...body, updated_at: new Date(now).toISOString() }));
  }),

  endpoint('get', '/v1/me/license', ({ db, me }) => db.licenses[mine(db, me).id] ?? FREE),
  endpoint<{ code: string }>('post', '/v1/me/license', ({ db, me, body, now }): License => {
    const { id } = mine(db, me);
    if (db.licenses[id]) throw refuse(409, 'already_licensed');
    if (body.code.trim().toUpperCase() !== DEMO_CODES.company) throw refuse(404, 'code_not_found');
    return (db.licenses[id] = {
      source: 'company', plan_label: 'Premium Individual', subscription: null,
      company: { company_name: 'Metalúrgica do Vale', contract_end_date: '2027-12-31', activated_at: new Date(now).toISOString(), active: true },
    });
  }),
];
