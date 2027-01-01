// What the person changes in the demo. It lives in localStorage, so it survives
// a reload and is the same in every tab. Readings and past days are not here:
// they are worked out (simulator.ts, diary.ts).
import type {
  Activity, Alert, CareInvite, CaregiverLink, ClinicalReport, ClinicianAssignment, Consent, Device, EmergencyContact, GlucoseLimits, GlucoseReading, InsulinLog,
  IrisMessage, License, Me, Meal, Patient,
} from '../api/types';
import type { Message } from '../features/telemedicine/api';
import { addDays, DAY, dayOf, instantOf, MINUTE } from '../lib/dates';
import { SIMULATOR } from '../lib/glucose';
import { ACCOUNTS, DEMO_CODES, IN_CLINIC, joaquim, manuel, maria, newcomer, PEOPLE, profileOf, teresa, type Person } from './people';
import { idOf } from './random';
import type { Visit } from './visits';

/** 'manual' is the value picked with the slider of the panel. */
export type Situation = 'normal' | 'falling' | 'low' | 'high' | 'silent' | 'manual';
export type Network = 'normal' | 'slow' | 'offline' | 'error';

export type Owned<T> = T & { patient_id: string };

export type Db = {
  version: number;
  situation: { patientId: string; kind: Situation; since: number; value?: number };
  network: Network;
  /** By user id. */
  accounts: Record<string, Me>;
  consents: Record<string, Consent[]>;
  messages: Record<string, IrisMessage[]>;
  /** By patient id. */
  patients: Record<string, Patient>;
  licenses: Record<string, License>;
  /** From when to when the simulated sensor of each patient sends readings. */
  sensors: Record<string, { from: number; until: number | null }>;
  devices: Owned<Device>[];
  /** By record id. `null` is a record the person deleted. */
  meals: Record<string, Owned<Meal> | null>;
  insulin: Record<string, Owned<InsulinLog> | null>;
  activities: Record<string, Owned<Activity> | null>;
  readings: Owned<GlucoseReading>[];
  alerts: Record<string, Pick<Alert, 'ack_status' | 'acknowledged_at' | 'acknowledged_by' | 'resolution_notes'>>;
  reports: Owned<ClinicalReport>[];
  deletedReports: string[];
  summaries: Record<string, string>;
  links: Owned<CaregiverLink>[];
  assignments: Owned<ClinicianAssignment>[];
  invites: Owned<CareInvite>[];
  contacts: Owned<EmergencyContact>[];
  /** The messages of each follow-up, by its id. */
  chats: Record<string, Message[]>;
  /** The consultations that were booked or changed, by id. The others are worked out (visits.ts). */
  visits: Record<string, Visit>;
};

const KEY = 'voltik-demo';
const VERSION = 3;

const ago = (days: number) => new Date(Date.now() - days * DAY).toISOString();

export const FREE: License = { source: 'free', plan_label: 'Voltik Base', company: null, subscription: null };

export const newDevice = (patient_id: string, device_type: Device['device_type'], brand_model: string, more: Partial<Device> = {}): Owned<Device> => ({
  id: idOf(`device ${patient_id} ${brand_model} ${more.created_at ?? ''}`), patient_id, device_type, brand_model, serial_or_mac: null, connection_status: 'active', connected_account: null, battery_percent: null,
  first_reading_at: ago(30), sensor_expires_at: null, last_synced_at: null, created_at: ago(30), updated_at: ago(30), ...more,
});

function seed(): Db {
  const link = (patient_id: string, user: Pick<Me, 'id' | 'full_name'>, relationship: string, permission_level: CaregiverLink['permission_level'], days: number): Owned<CaregiverLink> => ({
    id: idOf(`link ${patient_id} ${user.id}`), patient_id, user_id: user.id, full_name: user.full_name, relationship, permission_level,
    status: 'active', linked_at: ago(days), revoked_at: null, revocation_reason: null,
  });
  const contact = (full_name: string, relationship: string, phone: string, call_priority: number, notify_by_sms: boolean): Owned<EmergencyContact> => ({
    id: idOf(`contact ${full_name}`), patient_id: manuel.id, full_name, relationship, phone, call_priority, notify_by_sms, created_at: ago(30), updated_at: ago(30),
  });
  const message = (p: Person, sender_role: Message['sender_role'], clock: string, body: string, isRead = false): Message => {
    const at = instantOf(addDays(dayOf(Date.now()), -1), clock); // yesterday
    return {
      id: idOf(`message ${p.id} ${clock}`), sender_role, body, attachment_type: 'none', attached_report: null, sent_at: at.toISOString(),
      read_at: isRead ? new Date(at.getTime() + 20 * MINUTE).toISOString() : null,
    };
  };
  const patients = Object.fromEntries(PEOPLE.map((p) => [p.id, profileOf(p)]));
  patients[manuel.id]!.clinical_notes = 'Descidas ao fim da tarde nos dias de oficina. Rever o lanche das 16h na próxima consulta.';
  return {
    version: VERSION,
    situation: { patientId: manuel.id, kind: 'normal', since: 0 },
    network: 'normal',
    accounts: Object.fromEntries(Object.values(ACCOUNTS).map((me) => [me.id, me])),
    consents: {
      [manuel.userId]: (['terms_of_service', 'health_data_processing', 'external_ai_processing'] as const).map((consent_type) => ({
        consent_type, document_version: '1.0', created_at: ago(60), revoked_at: null,
      })),
    },
    messages: {}, patients, licenses: {}, meals: {}, insulin: {}, activities: {}, readings: [], alerts: {}, reports: [], deletedReports: [], summaries: {},
    sensors: Object.fromEntries(PEOPLE.map((p) => [p.id, { from: 0, until: null }])),
    devices: [
      newDevice(manuel.id, 'cgm_sensor', SIMULATOR, { battery_percent: 82, sensor_expires_at: ago(-9) }),
      newDevice(manuel.id, 'smartwatch', 'Samsung Galaxy Watch7', { battery_percent: 64 }),
    ],
    links: [
      link(manuel.id, ACCOUNTS.ines, 'Filha', 'full_access', 60),
      link(manuel.id, { id: idOf('user pedro'), full_name: 'Pedro Sousa' }, 'Filho', 'alerts_only', 45),
      link(maria.id, ACCOUNTS.ines, 'Neta', 'alerts_and_values', 50),
      link(joaquim.id, ACCOUNTS.ines, 'Vizinha', 'alerts_only', 20),
    ],
    assignments: IN_CLINIC.map((p, i) => assignment(p.id, ago(120 - i * 12).slice(0, 10))),
    invites: [{
      id: idOf('invite teresa'), patient_id: teresa.id, invite_type: 'caregiver', code: DEMO_CODES.invite, permission_level: 'alerts_and_values', relationship: 'Amiga',
      created_at: ago(0), expires_at: ago(-3),
    }],
    contacts: [contact('Inês Sousa', 'Filha', '+351912000001', 1, true), contact('Pedro Sousa', 'Filho', '+351912000002', 2, false)],
    chats: {
      [followUpId(manuel.id)]: [
        message(manuel, 'patient', '09:12', 'Bom dia, doutora. Nos dias de oficina tenho descido ao fim da tarde.', true),
        message(manuel, 'professional', '09:40', 'Bom dia, Manuel. Obrigada por avisar. Falamos disso na consulta.'),
      ],
      [followUpId(maria.id)]: [message(maria, 'patient', '16:25', 'Boa tarde. Posso mudar a hora da consulta?')],
    },
    visits: {},
  };
}

const followUpId = (patient_id: string) => idOf(`assignment ${patient_id}`);

/** Ana follows this patient. */
export const assignment = (patient_id: string, start_date: string): Owned<ClinicianAssignment> => ({
  id: followUpId(patient_id), patient_id, professional_id: idOf('professional ana'), full_name: ACCOUNTS.ana.full_name, specialty: 'endocrinology',
  specialty_label: 'Endocrinologia', institution: 'Clínica do Vale', status: 'active', start_date, end_date: null,
});

let memory: Db | null = null; // when the browser blocks storage

export function readDb(): Db {
  try {
    const text = localStorage.getItem(KEY);
    const stored = text ? (JSON.parse(text) as Db) : null;
    if (stored?.version === VERSION) return stored;
  } catch {
    if (memory) return memory;
  }
  return saveDb(seed());
}

export function saveDb(db: Db): Db {
  memory = db;
  try {
    localStorage.setItem(KEY, JSON.stringify(db));
  } catch {
    // Storage blocked: the demo works, and forgets the changes on reload.
  }
  return db;
}

/** Reads, changes and saves. */
export function change(edit: (db: Db) => void): void {
  const db = readDb();
  edit(db);
  saveDb(db);
}

export const resetDb = (): void => void saveDb(seed());

/** The account of a user. As in the API, someone is a caregiver while they follow at least one person. */
export function accountOf(db: Db, userId: string): Me | null {
  const me = db.accounts[userId];
  if (!me) return null;
  const others = me.profile_types.filter((type) => type !== 'caregiver');
  const follows = db.links.some((l) => l.user_id === userId && l.status === 'active');
  return { ...me, profile_types: follows ? [...others, 'caregiver'] : others };
}

/** The patient profile of an account, if it has one. */
export function patientIdOf(db: Db, userId: string): string | null {
  const id = PEOPLE.find((p) => p.userId === userId)?.id ?? idOf(`patient ${userId}`);
  return db.patients[id] ? id : null;
}

/** The person behind a patient profile, for the simulator. */
export function personOf(db: Db, patientId: string): Person | null {
  const known = PEOPLE.find((p) => p.id === patientId);
  if (known) return known;
  const me = Object.values(db.accounts).find((a) => idOf(`patient ${a.id}`) === patientId);
  return me && db.patients[patientId] ? newcomer(db.patients[patientId], me) : null;
}

/** The name the person uses now: it can be changed in the profile. */
export const nameOf = (db: Db, p: Person): string => db.accounts[p.userId]?.full_name ?? p.name;

export function limitsOf(db: Db, patientId: string): GlucoseLimits {
  const { target_min_mg_dl, target_max_mg_dl, critical_low_mg_dl, critical_high_mg_dl } = db.patients[patientId]!;
  return { target_min_mg_dl, target_max_mg_dl, critical_low_mg_dl, critical_high_mg_dl };
}
