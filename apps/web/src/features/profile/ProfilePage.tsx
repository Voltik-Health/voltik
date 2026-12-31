import type { ReactNode } from 'react';

import type { CareTeam, EmergencyContactList, License, Patient } from '../../api/types';
import { CardIcon, PhoneIcon, SensorIcon, TargetIcon, UserIcon, UsersIcon } from '../../components/icons';
import { PageHead } from '../../components/ui/PageHead';
import { RowLink } from '../../components/ui/RowLink';
import { useCopy } from '../i18n/useLocale';
import { useGet } from '../portal/data';
import { AccountSection } from './AccountSection';
import { diabetesNames, therapyNames } from './texts';
import { WhoIAm } from './WhoIAm';

const pt = {
  title: 'Perfil',
  mine: 'Sobre si',
  personal: 'Dados pessoais',
  limits: 'Limites',
  range: (low: number, high: number) => `${low} a ${high} mg/dL`,
  team: 'Quem vê os meus dados',
  people: (n: number) => (n === 0 ? 'Ninguém, por agora' : n === 1 ? '1 pessoa' : `${n} pessoas`),
  contacts: 'Contactos de emergência',
  noContacts: 'Nenhum contacto',
  devices: 'Dispositivos',
  devicesAbout: 'Sensor, relógio e medidor',
  plan: 'Subscrição',
};
const en: typeof pt = {
  title: 'Profile',
  mine: 'About you',
  personal: 'Personal details',
  limits: 'Limits',
  range: (low, high) => `${low} to ${high} mg/dL`,
  team: 'Who sees my data',
  people: (n) => (n === 0 ? 'Nobody, for now' : n === 1 ? '1 person' : `${n} people`),
  contacts: 'Emergency contacts',
  noContacts: 'No contacts',
  devices: 'Devices',
  devicesAbout: 'Sensor, watch and meter',
  plan: 'Subscription',
};

/** "Perfil" of a patient: a line for each thing that can be changed, with how it is now. */
export function ProfilePage() {
  const t = useCopy({ pt, en });
  const types = useCopy(diabetesNames);
  const therapies = useCopy(therapyNames);
  const patient = useGet<Patient>('/v1/me/patient').data;
  const team = useGet<CareTeam>('/v1/me/care-team').data;
  const contacts = useGet<EmergencyContactList>('/v1/me/emergency-contacts').data?.items;
  const license = useGet<License>('/v1/me/license').data;
  const following = team && [...team.caregivers, ...team.clinicians].filter((p) => p.status === 'active').length;

  return (
    <div className="page page--narrow">
      <PageHead title={t.title} />
      <WhoIAm />
      <section className="block" aria-labelledby="mine">
        <h2 id="mine">{t.mine}</h2>
        <ul className="rows">
          <Line to="dados" icon={<UserIcon />} title={t.personal}>
            {patient && [types[patient.diabetes_type], patient.current_therapy && therapies[patient.current_therapy]].filter(Boolean).join(', ')}
          </Line>
          <Line to="limites" icon={<TargetIcon />} title={t.limits}>
            {patient && t.range(patient.target_min_mg_dl, patient.target_max_mg_dl)}
          </Line>
          <Line to="equipa" icon={<UsersIcon />} title={t.team}>
            {following !== undefined && t.people(following)}
          </Line>
          <Line to="emergencia" icon={<PhoneIcon />} title={t.contacts}>
            {contacts && (contacts.map((c) => c.full_name).join(', ') || t.noContacts)}
          </Line>
          <Line to="dispositivos" icon={<SensorIcon />} title={t.devices}>
            {t.devicesAbout}
          </Line>
          <Line to="subscricao" icon={<CardIcon />} title={t.plan}>
            {license?.plan_label}
          </Line>
        </ul>
      </section>
      <AccountSection />
    </div>
  );
}

/** A line is there from the start; what it says about now arrives with the answer of the API. */
function Line({ to, icon, title, children }: { to: string; icon: ReactNode; title: string; children?: ReactNode }) {
  return (
    <li>
      <RowLink to={to} start={<span className="badge">{icon}</span>} title={title}>
        {children}
      </RowLink>
    </li>
  );
}
