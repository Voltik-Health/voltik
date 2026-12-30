import type { DiabetesType, GlucoseLimits, Me, Patient, ProfileType, Therapy } from '../api/types';
import { idOf } from './random';

/** What makes the glucose of a person move (simulator.ts). */
export type Rhythm = {
  /** Around which value it stays, in mg/dL. */
  base: number;
  /** How much each gram of carbohydrate raises it. */
  perCarb: number;
  /** How much physical work or exercise lowers it. */
  effort: number;
  /** How restless it is without a reason. */
  noise: number;
};

export type Person = {
  id: string;
  userId: string;
  name: string;
  birthDate: string;
  type: DiabetesType;
  therapy: Therapy;
  occupation: string | null;
  weightKg: number;
  heightCm: number;
  worksHard: boolean;
  rhythm: Rhythm;
  /** Minutes since the last reading arrived, when the phone is out of reach. */
  behind?: number;
  /** Someone who signed up in the demo: the diary starts empty. */
  isNew?: boolean;
};

export const DEFAULT_LIMITS: GlucoseLimits = { target_min_mg_dl: 70, target_max_mg_dl: 180, critical_low_mg_dl: 55, critical_high_mg_dl: 250 };

const person = (key: string, about: Omit<Person, 'id' | 'userId'>): Person => ({ id: idOf(`patient ${key}`), userId: idOf(`user ${key}`), ...about });

export const manuel = person('manuel', {
  name: 'Manuel Sousa', birthDate: '1968-03-02', type: 'type_1', therapy: 'multiple_daily_injections',
  occupation: 'Serralheiro', weightKg: 82.5, heightCm: 174, worksHard: true, rhythm: { base: 112, perCarb: 2, effort: 82, noise: 14 },
});
export const maria = person('maria', {
  name: 'Maria Fernandes', birthDate: '1945-06-18', type: 'type_2', therapy: 'multiple_daily_injections',
  occupation: null, weightKg: 68, heightCm: 158, worksHard: false, rhythm: { base: 124, perCarb: 1.9, effort: 46, noise: 14 },
});
export const joana = person('joana', {
  name: 'Joana Pires', birthDate: '2002-01-24', type: 'type_1', therapy: 'insulin_pump',
  occupation: 'Estudante', weightKg: 60.5, heightCm: 167, worksHard: false, rhythm: { base: 94, perCarb: 1.9, effort: 56, noise: 17 },
});
export const hugo = person('hugo', {
  name: 'Hugo Carvalho', birthDate: '1981-09-09', type: 'type_1', therapy: 'multiple_daily_injections',
  occupation: 'Motorista', weightKg: 91, heightCm: 180, worksHard: true, rhythm: { base: 118, perCarb: 2.5, effort: 130, noise: 26 }, behind: 42,
});
export const fernando = person('fernando', {
  name: 'Fernando Alves', birthDate: '1959-11-30', type: 'type_2', therapy: 'multiple_daily_injections',
  occupation: 'Reformado', weightKg: 88, heightCm: 171, worksHard: false, rhythm: { base: 144, perCarb: 1.7, effort: 26, noise: 14 },
});
export const sofia = person('sofia', {
  name: 'Sofia Martins', birthDate: '1993-04-12', type: 'type_1', therapy: 'insulin_pump',
  occupation: 'Professora', weightKg: 63, heightCm: 165, worksHard: false, rhythm: { base: 98, perCarb: 1.35, effort: 46, noise: 13 },
});
export const joaquim = person('joaquim', {
  name: 'Joaquim Alves', birthDate: '1952-08-05', type: 'type_2', therapy: 'multiple_daily_injections',
  occupation: 'Reformado', weightKg: 79, heightCm: 169, worksHard: false, rhythm: { base: 106, perCarb: 2, effort: 100, noise: 19 },
});
export const teresa = person('teresa', {
  name: 'Teresa Lopes', birthDate: '1961-02-14', type: 'type_1', therapy: 'insulin_pump',
  occupation: 'Costureira', weightKg: 65, heightCm: 162, worksHard: false, rhythm: { base: 98, perCarb: 1.8, effort: 60, noise: 15 },
});

export const PEOPLE: readonly Person[] = [manuel, maria, joana, hugo, fernando, sofia, joaquim, teresa];
/** The patients of the clinician when the demo starts. */
export const IN_CLINIC: readonly Person[] = [manuel, maria, joana, hugo, fernando, sofia];

/** A person who signed up in the demo, with a rhythm like Manuel's. */
export const newcomer = (patient: Patient, me: Me): Person => ({
  id: patient.id, userId: me.id, name: me.full_name, birthDate: patient.birth_date, type: patient.diabetes_type,
  therapy: patient.current_therapy ?? 'multiple_daily_injections', occupation: patient.occupation, weightKg: patient.weight_kg ?? 70, heightCm: patient.height_cm ?? 170,
  worksHard: false, rhythm: { base: 108, perCarb: 1.7, effort: 60, noise: 13 }, isNew: true,
});

/** The profile of a person of the demo, as the API keeps it. */
export const profileOf = (p: Person): Patient => ({
  id: p.id, birth_date: p.birthDate, gender: null, occupation: p.occupation, diabetes_type: p.type, current_therapy: p.therapy, ...DEFAULT_LIMITS,
  weight_kg: p.weightKg, height_cm: p.heightCm, weekly_reports_enabled: true, clinical_notes: null, created_at: '2026-10-01T09:00:00Z', updated_at: '2026-10-01T09:00:00Z',
});

export type AccountKey = 'manuel' | 'ines' | 'ana' | 'nova';

const account = (key: AccountKey, full_name: string, profile_types: ProfileType[], userId = idOf(`user ${key}`)): Me => ({
  id: userId, email: `${key}@example.com`, full_name, phone: null, profile_photo_url: null, account_status: 'active', profile_types, created_at: '2026-10-01T09:00:00Z',
});

/** The accounts to sign in with. 'nova' has no profile yet: it goes through the start. */
export const ACCOUNTS: Record<AccountKey, Me> = {
  manuel: { ...account('manuel', manuel.name, ['patient'], manuel.userId), phone: '+351912345678' },
  ines: account('ines', 'Inês Sousa', ['caregiver']),
  ana: account('ana', 'Ana Ribeiro', ['health_professional']),
  nova: account('nova', 'Rita Moreira', []),
};

/** Codes that work once in the demo; the panel shows them. */
export const DEMO_CODES = { invite: 'K7MQ2XRP', company: 'MVALE-7Q4K' } as const;
