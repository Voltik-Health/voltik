import { PlusIcon } from '../../components/icons';
import { PageHead } from '../../components/ui/PageHead';
import { RowLink } from '../../components/ui/RowLink';
import { useCopy } from '../i18n/useLocale';
import { AccountForm } from './AccountForm';
import { AccountSection } from './AccountSection';

const copy = { pt: { title: 'Perfil' }, en: { title: 'Profile' } };

/** The profile of who follows other people, a caregiver or a clinician: the account, and one more person to follow. */
export function FollowerProfile({ join }: { join: { to: string; title: string; about: string } }) {
  const t = useCopy(copy);
  return (
    <div className="page page--narrow">
      <PageHead title={t.title} />
      <AccountForm />
      <ul className="rows">
        <li>
          <RowLink
            to={join.to}
            start={
              <span className="badge">
                <PlusIcon />
              </span>
            }
            title={join.title}
          >
            {join.about}
          </RowLink>
        </li>
      </ul>
      <AccountSection />
    </div>
  );
}
