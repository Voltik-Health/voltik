import { Link } from 'react-router';

import type { FollowedPatient, FollowedPatientList } from '../../api/types';
import { PlusIcon, UsersIcon } from '../../components/icons';
import { PageHead } from '../../components/ui/PageHead';
import { EmptyState, Loaded } from '../../components/ui/states';
import { firstName } from '../../lib/names';
import { useNow } from '../../lib/useNow';
import { useCopy } from '../i18n/useLocale';
import { LISTS, useGet } from '../portal/data';
import { firstWhoNeeds, isSilent, needsLook, seesValues } from './followed';
import { HOME, PEOPLE } from './paths';
import { PersonRow } from './PersonRow';
import './care.css';

const pt = {
  title: 'Acompanhados',
  look: (names: string) => `Precisa de atenção: ${names}.`,
  silent: (names: string) => `Sem valores recentes: ${names}.`,
  noAlerts: 'Sem alertas por ver.',
  fine: (n: number): string => (n === 1 ? 'Está tudo bem.' : n === 2 ? 'Estão os dois bem.' : 'Estão todos bem.'),
  join: 'Acompanhar alguém',
  none: 'Ainda não acompanha ninguém',
  noneAbout: 'Peça um código à pessoa que quer acompanhar.',
};
const en: typeof pt = {
  title: 'Followed',
  look: (names) => `Needs attention: ${names}.`,
  silent: (names) => `No recent readings: ${names}.`,
  noAlerts: 'No unseen alerts.',
  fine: (n) => (n === 1 ? 'All is well.' : n === 2 ? 'They are both fine.' : 'Everyone is fine.'),
  join: 'Follow someone',
  none: 'You do not follow anyone yet',
  noneAbout: 'Ask the person you want to follow for a code.',
};

/** "Acompanhados": first whether everyone is well, and then each person, whoever needs a look first. */
export function PeoplePage() {
  const t = useCopy({ pt, en });
  const now = useNow();
  const people = useGet<FollowedPatientList>(PEOPLE, { every: LISTS });
  const join = (
    <Link className="button button--soft" to={`${HOME}/convite`}>
      <PlusIcon />
      {t.join}
    </Link>
  );

  /** "Estão todos bem" only when it is known: not without recent values, nor for who shares only the alerts. */
  function headline(all: FollowedPatient[]) {
    const names = (some: FollowedPatient[]) => some.map((p) => firstName(p.full_name)).join(', ');
    const look = all.filter((p) => needsLook(p, now));
    const silent = all.filter((p) => isSilent(p, now));
    if (look.length) return t.look(names(look));
    if (silent.length) return t.silent(names(silent));
    return all.every(seesValues) ? t.fine(all.length) : t.noAlerts;
  }

  return (
    <div className="page">
      <PageHead title={t.title}>{!!people.data?.items.length && join}</PageHead>
      <Loaded
        query={people}
        tall
        isEmpty={({ items }) => items.length === 0}
        empty={
          <EmptyState icon={<UsersIcon />} title={t.none} action={join}>
            {t.noneAbout}
          </EmptyState>
        }
      >
        {({ items }) => (
          <>
            <p className="headline" role="status">
              {headline(items)}
            </p>
            <ul className="rows">
              {firstWhoNeeds(items, now).map((person) => (
                <PersonRow key={person.link_id} person={person} now={now} />
              ))}
            </ul>
          </>
        )}
      </Loaded>
    </div>
  );
}
