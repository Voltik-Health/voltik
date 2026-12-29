import { Link } from 'react-router';

import type { CareTeam } from '../../api/types';
import { StethoscopeIcon } from '../../components/icons';
import { Avatar } from '../../components/ui/Avatar';
import { PageHead } from '../../components/ui/PageHead';
import { EmptyState, Loaded } from '../../components/ui/states';
import { dateText } from '../../lib/dates';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet } from '../portal/data';

const pt = {
  title: 'Médico',
  team: 'Quem o acompanha',
  since: (day: string) => `Desde ${day}`,
  soon: 'As consultas por vídeo e as mensagens aparecem aqui em breve.',
  none: 'Ainda não tem médicos associados',
  noneAbout: 'Um profissional de saúde só vê os seus dados se o convidar.',
  invite: 'Convidar um profissional',
};
const en: typeof pt = {
  title: 'Doctor',
  team: 'Who follows you',
  since: (day) => `Since ${day}`,
  soon: 'Video consultations and messages will show up here soon.',
  none: 'You have no doctors yet',
  noneAbout: 'A health professional only sees your data if you invite them.',
  invite: 'Invite a professional',
};

/**
 * "Médico": who follows the person. Consultations and messages are made in DVT-89:
 * when they arrive, its <PatientDoctor /> takes the place of this page.
 */
export function DoctorPage() {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const team = useGet<CareTeam>('/v1/me/care-team');
  return (
    <div className="page page--narrow">
      <PageHead title={t.title} />
      <Loaded
        query={team}
        isEmpty={({ clinicians }) => !clinicians.some((c) => c.status === 'active')}
        empty={
          <EmptyState
            icon={<StethoscopeIcon />}
            title={t.none}
            action={
              <Link className="button button--primary" to="/portal/paciente/perfil/equipa">
                {t.invite}
              </Link>
            }
          >
            {t.noneAbout}
          </EmptyState>
        }
      >
        {({ clinicians }) => (
          <section className="block" aria-labelledby="team">
            <h2 id="team">{t.team}</h2>
            <ul className="rows">
              {clinicians
                .filter((c) => c.status === 'active')
                .map((c) => (
                  <li key={c.id} className="row">
                    <Avatar name={c.full_name} />
                    <span className="row__text">
                      <strong>{c.full_name}</strong>
                      <span lang="pt-PT">{[c.specialty_label, c.institution].filter(Boolean).join(', ')}</span>
                      <span>{t.since(dateText(c.start_date, locale))}</span>
                    </span>
                  </li>
                ))}
            </ul>
            <p className="lede">{t.soon}</p>
          </section>
        )}
      </Loaded>
    </div>
  );
}
