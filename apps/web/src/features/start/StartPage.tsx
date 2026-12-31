import type { ReactNode } from 'react';

import { HeartPulseIcon, StethoscopeIcon, UsersIcon } from '../../components/icons';
import { PageHead } from '../../components/ui/PageHead';
import { RowLink } from '../../components/ui/RowLink';
import { firstName } from '../../lib/names';
import { roles, type RoleId } from '../auth/roles';
import { useCopy } from '../i18n/useLocale';
import { START_OF } from '../portal/firstPage';
import { useMe } from '../session/sessionContext';

const pt = {
  hello: (name: string) => `Olá, ${name}`,
  how: 'Como vai usar a Voltik?',
  later: 'Pode ter mais do que um perfil na mesma conta.',
};
const en: typeof pt = {
  hello: (name) => `Hello, ${name}`,
  how: 'How will you use Voltik?',
  later: 'You can have more than one profile in the same account.',
};

const icons: Record<RoleId, ReactNode> = { paciente: <HeartPulseIcon />, cuidador: <UsersIcon />, profissional: <StethoscopeIcon /> };

/** /portal/comecar: for an account that has no profile yet, or that wants another one. */
export function StartPage() {
  const t = useCopy({ pt, en });
  const roleList = useCopy(roles);
  const me = useMe();
  return (
    <div className="page page--narrow">
      <PageHead title={t.hello(firstName(me.full_name))} />
      <section className="sheet" aria-labelledby="how">
        <h2 id="how">{t.how}</h2>
        <ul className="rows">
          {roleList.map((role) => (
            <li key={role.id}>
              <RowLink to={START_OF[role.id]} start={<span className="badge">{icons[role.id]}</span>} title={role.title}>
                {role.summary}
              </RowLink>
            </li>
          ))}
        </ul>
        <p className="muted">{t.later}</p>
      </section>
    </div>
  );
}
