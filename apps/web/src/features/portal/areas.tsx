import type { ReactNode } from 'react';

import type { Me, ProfileType } from '../../api/types';
import { BellIcon, CalendarIcon, ChartIcon, DiaryIcon, HomeIcon, IrisMark, MessageIcon, StethoscopeIcon, UsersIcon } from '../../components/icons';
import type { Localized } from '../i18n/useLocale';

// The portal has three parts, one for each kind of profile. A person can have more than one.
export type AreaId = 'paciente' | 'cuidador' | 'clinico';
export type Tab = {
  to: string;
  label: Localized<string>;
  icon: ReactNode;
  /** The pages that open from the first tab, which stays marked on them. */
  pages?: string;
  /** Shows how many alerts nobody saw yet. */
  unseen?: boolean;
};
export type Area = { id: AreaId; profile: ProfileType; name: Localized<string>; tabs: Tab[] };

export const AREAS: Record<AreaId, Area> = {
  paciente: {
    id: 'paciente',
    profile: 'patient',
    name: { pt: 'Paciente', en: 'Patient' },
    tabs: [
      { to: '/portal/paciente', label: { pt: 'Início', en: 'Home' }, icon: <HomeIcon /> },
      { to: '/portal/paciente/diario', label: { pt: 'Diário', en: 'Diary' }, icon: <DiaryIcon /> },
      { to: '/portal/paciente/historico', label: { pt: 'Histórico', en: 'History' }, icon: <ChartIcon /> },
      { to: '/portal/paciente/medico', label: { pt: 'Médico', en: 'Doctor' }, icon: <StethoscopeIcon /> },
      { to: '/portal/paciente/iris', label: { pt: 'Iris', en: 'Iris' }, icon: <IrisMark size={22} /> },
    ],
  },
  cuidador: {
    id: 'cuidador',
    profile: 'caregiver',
    name: { pt: 'Cuidador', en: 'Caregiver' },
    tabs: [
      { to: '/portal/cuidador', label: { pt: 'Acompanhados', en: 'Followed' }, icon: <UsersIcon />, pages: '/portal/cuidador/pessoas/' },
      { to: '/portal/cuidador/alertas', label: { pt: 'Alertas', en: 'Alerts' }, icon: <BellIcon />, unseen: true },
    ],
  },
  clinico: {
    id: 'clinico',
    profile: 'health_professional',
    name: { pt: 'Profissional de saúde', en: 'Health professional' },
    tabs: [
      { to: '/portal/clinico', label: { pt: 'Pacientes', en: 'Patients' }, icon: <UsersIcon />, pages: '/portal/clinico/pacientes/' },
      { to: '/portal/clinico/consultas', label: { pt: 'Consultas', en: 'Consultations' }, icon: <CalendarIcon /> },
      { to: '/portal/clinico/mensagens', label: { pt: 'Mensagens', en: 'Messages' }, icon: <MessageIcon /> },
    ],
  },
};

/** The parts of the portal this person can open. */
export const areasOf = (me: Me): Area[] => Object.values(AREAS).filter((area) => me.profile_types.includes(area.profile));

const KEY = 'voltik-area';

/** Whoever has more than one profile comes back to the one they used last. */
export const saveArea = (area: AreaId) => localStorage.setItem(KEY, area);
export const lastArea = () => localStorage.getItem(KEY);
