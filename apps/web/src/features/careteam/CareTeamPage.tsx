import { useState } from 'react';

import type { CareInviteList, CareTeam } from '../../api/types';
import { PlusIcon, UsersIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { PageHead } from '../../components/ui/PageHead';
import { EmptyState, Loaded } from '../../components/ui/states';
import { useCopy } from '../i18n/useLocale';
import { together, useGet } from '../portal/data';
import { CaregiverRow } from './CaregiverRow';
import { ClinicianRow } from './ClinicianRow';
import { InviteDialog } from './InviteDialog';
import { InviteRow } from './InviteRow';
import { INVITES, TEAM } from './paths';
import './careteam.css';

const pt = {
  title: 'Quem vê os meus dados',
  back: 'Perfil',
  invite: 'Convidar alguém',
  family: 'Família e cuidadores',
  professionals: 'Profissionais de saúde',
  invites: 'Convites por usar',
  none: 'Ninguém vê os seus dados',
  noneAbout: 'Pode convidar um familiar e escolher o que ele vê.',
};
const en: typeof pt = {
  title: 'Who sees my data',
  back: 'Profile',
  invite: 'Invite someone',
  family: 'Family and carers',
  professionals: 'Health professionals',
  invites: 'Invitations not used yet',
  none: 'Nobody sees your data',
  noneAbout: 'You can invite a relative and choose what they see.',
};

/** "Quem vê os meus dados": what each person sees, in words. It can be changed or taken away at any time. */
export function CareTeamPage() {
  const t = useCopy({ pt, en });
  const team = useGet<CareTeam>(TEAM);
  const invites = useGet<CareInviteList>(INVITES);
  const [inviting, setInviting] = useState(false);

  return (
    <div className="page page--narrow">
      <PageHead title={t.title} back={{ to: '/portal/paciente/perfil', label: t.back }}>
        <Button icon={<PlusIcon />} onClick={() => setInviting(true)}>
          {t.invite}
        </Button>
      </PageHead>
      <Loaded query={together<[CareTeam, CareInviteList]>(team, invites)} tall>
        {([people, { items: waiting }]) => {
          const caregivers = people.caregivers.filter((c) => c.status === 'active');
          const clinicians = people.clinicians.filter((c) => c.status === 'active');
          return (
            <>
              {!caregivers.length && !clinicians.length && (
                <EmptyState icon={<UsersIcon />} title={t.none}>
                  {t.noneAbout}
                </EmptyState>
              )}
              {caregivers.length > 0 && (
                <section className="block" aria-labelledby="family">
                  <h2 id="family">{t.family}</h2>
                  <ul className="rows">
                    {caregivers.map((c) => (
                      <CaregiverRow key={c.id} caregiver={c} />
                    ))}
                  </ul>
                </section>
              )}
              {clinicians.length > 0 && (
                <section className="block" aria-labelledby="professionals">
                  <h2 id="professionals">{t.professionals}</h2>
                  <ul className="rows">
                    {clinicians.map((c) => (
                      <ClinicianRow key={c.id} clinician={c} />
                    ))}
                  </ul>
                </section>
              )}
              {waiting.length > 0 && (
                <section className="block" aria-labelledby="invites">
                  <h2 id="invites">{t.invites}</h2>
                  <ul className="rows">
                    {waiting.map((invite) => (
                      <InviteRow key={invite.id} invite={invite} />
                    ))}
                  </ul>
                </section>
              )}
            </>
          );
        }}
      </Loaded>
      {inviting && <InviteDialog onClose={() => setInviting(false)} />}
    </div>
  );
}
